package com.example.scout.data.ingestion

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.scout.ScoutApplication
import com.example.scout.domain.alerts.AlertDecision
import com.example.scout.domain.alerts.AlertPolicy
import com.example.scout.domain.extraction.DealTextParser
import com.example.scout.domain.matching.DealMatcher
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.pricing.PriceAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Lightweight, privacy-conscious NotificationListenerService.
 *
 * Strictly checks the cached allowlist before reading any notification extras,
 * ignores unrelated personal apps, runs all matching/persistence off the main thread
 * without making background network requests, and alerts only on worthwhile matches.
 */
class ScoutNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedPreferences: UserPreferences = UserPreferences()

    override fun onCreate() {
        super.onCreate()
        val appContainer = (application as ScoutApplication).appContainer
        serviceScope.launch {
            appContainer.userPreferencesRepository.observe().collect { prefs ->
                cachedPreferences = prefs
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val prefs = cachedPreferences

        // Reject disabled state and non-allowlisted packages before touching notification extras.
        if (!prefs.notificationIngestionEnabled) return
        val packageName = posted.packageName ?: return
        if (packageName !in prefs.monitoredPackages) return

        val notification = posted.notification ?: return
        val extras = notification.extras ?: return

        val snapshot = NotificationSnapshot(
            packageName = packageName,
            isOngoing = posted.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0,
            isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        )

        val candidate = NotificationFilter.evaluate(
            snapshot = snapshot,
            ingestionEnabled = prefs.notificationIngestionEnabled,
            monitoredPackages = prefs.monitoredPackages
        ) ?: return

        val appContainer = (application as ScoutApplication).appContainer
        serviceScope.launch {
            val outcome = appContainer.ingestRawDealUseCase(
                source = DealSource.NOTIFICATION,
                rawTitle = candidate.rawTitle,
                rawText = candidate.rawText,
                sourcePackage = candidate.sourcePackage
            )
            if (outcome !is DealIngestionOutcome.Saved) return@launch

            val deal = outcome.deal
            val parsed = DealTextParser.parse(deal, System.currentTimeMillis())
            if (parsed != null) {
                appContainer.dealRepository.saveEnrichment(parsed)
                val productKey = PriceAnalyzer.deriveProductKey(parsed)
                val latest = appContainer.priceHistoryRepository.getLatestForProduct(productKey)
                PriceAnalyzer.toObservationOrNull(parsed, latest)?.let { obs ->
                    appContainer.priceHistoryRepository.record(obs)
                }
            }

            val latestPrefs = appContainer.userPreferencesRepository.observe().first()
            if (!latestPrefs.alertsEnabled) return@launch

            val wishlist = appContainer.wishlistRepository.observeAll().first()
            val evaluation = DealMatcher.evaluate(deal, parsed, wishlist)
            val feedback = appContainer.dealFeedbackRepository.observeAll().first()[deal.id]?.status
            val decision = AlertPolicy.decide(deal.fingerprint, evaluation, feedback, latestPrefs)
            if (decision is AlertDecision.Send) {
                val sent = appContainer.notifier.showDealAlert(deal, parsed, evaluation, decision.channel)
                if (sent) {
                    appContainer.userPreferencesRepository.recordAlertSent(deal.fingerprint)
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
