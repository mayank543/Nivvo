package com.example.scout.data.ingestion

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.scout.ScoutApplication
import com.example.scout.domain.alerts.AlertDecision
import com.example.scout.domain.alerts.AlertPolicy
import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.extraction.DealTextParser
import com.example.scout.domain.extraction.PlatformSaleDetector
import com.example.scout.domain.filtering.NoiseFilterPolicy
import com.example.scout.domain.matching.DealMatcher
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput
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
 * skips personal noise (women's/kids'/appliances) unless it matches the active
 * wishlist, records privacy-safe diagnostics, and alerts only on worthwhile matches.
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

    override fun onListenerConnected() {
        super.onListenerConnected()
        (application as ScoutApplication).appContainer.notificationDiagnostics.setListenerConnected(true)
    }

    override fun onListenerDisconnected() {
        (application as ScoutApplication).appContainer.notificationDiagnostics.setListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val prefs = cachedPreferences
        val appContainer = (application as ScoutApplication).appContainer
        val diagnostics = appContainer.notificationDiagnostics
        val packageName = posted.packageName ?: return

        // Reject disabled state and non-allowlisted packages before touching notification extras.
        if (!prefs.notificationIngestionEnabled) {
            if (packageName in prefs.monitoredPackages) {
                diagnostics.record(packageName, DiagnosticStatus.IGNORED, "Capture toggle is off")
            }
            return
        }
        if (packageName !in prefs.monitoredPackages) {
            return
        }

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

        val decision = NotificationFilter.evaluateWithReason(
            snapshot = snapshot,
            ingestionEnabled = prefs.notificationIngestionEnabled,
            monitoredPackages = prefs.monitoredPackages
        )
        val candidate = when (decision) {
            is NotificationFilterDecision.Capture -> decision.candidate
            is NotificationFilterDecision.Skip -> {
                diagnostics.record(packageName, DiagnosticStatus.IGNORED, decision.reason)
                return
            }
        }

        serviceScope.launch {
            val latestPrefs = appContainer.userPreferencesRepository.observe().first()
            val wishlist = appContainer.wishlistRepository.observeAll().first()

            // Pre-evaluate against active wishlist & personal noise filter before saving.
            val now = System.currentTimeMillis()
            val urlInfo = DealFingerprinter.extractFirstUrl(candidate.rawText)
                ?: candidate.rawTitle?.let(DealFingerprinter::extractFirstUrl)
            val previewDeal = RawDealInput(
                id = "preview",
                source = DealSource.NOTIFICATION,
                sourcePackage = candidate.sourcePackage,
                rawTitle = candidate.rawTitle,
                rawText = candidate.rawText,
                extractedUrl = urlInfo?.rawUrl,
                normalizedUrl = urlInfo?.normalizedUrl,
                fingerprint = "",
                receivedAtEpochMillis = now
            )
            val previewParsed = DealTextParser.parse(previewDeal, now)
            val previewEval = DealMatcher.evaluate(previewDeal, previewParsed, wishlist)
            val matchedItem = previewEval.matchedWishlistItemId?.let { id ->
                wishlist.firstOrNull { it.id == id }
            }
            if (NoiseFilterPolicy.isExcludedByWomensOrKids(previewDeal, previewParsed, latestPrefs, matchedItem)) {
                diagnostics.record(packageName, DiagnosticStatus.IGNORED, "Filtered: women/kids")
                return@launch
            }
            val liveSale = if (!previewEval.verdict.isRelevant) {
                PlatformSaleDetector.detect(previewDeal, previewParsed)
            } else {
                null
            }
            if (liveSale == null) {
                val noiseReason = NoiseFilterPolicy.exclusionReason(
                    deal = previewDeal,
                    enrichment = previewParsed,
                    evaluation = previewEval,
                    preferences = latestPrefs,
                    matchedWishlistItem = matchedItem
                )
                if (noiseReason != null) {
                    diagnostics.record(packageName, DiagnosticStatus.IGNORED, noiseReason)
                    return@launch
                }
            }

            val outcome = appContainer.ingestRawDealUseCase(
                source = DealSource.NOTIFICATION,
                rawTitle = candidate.rawTitle,
                rawText = candidate.rawText,
                sourcePackage = candidate.sourcePackage
            )
            when (outcome) {
                is DealIngestionOutcome.Saved -> {
                    diagnostics.record(packageName, DiagnosticStatus.CAPTURED, "Saved to Home")
                }
                is DealIngestionOutcome.Duplicate -> {
                    diagnostics.record(packageName, DiagnosticStatus.DUPLICATE, "Duplicate skipped")
                    return@launch
                }
                DealIngestionOutcome.IgnoredEmpty -> {
                    diagnostics.record(packageName, DiagnosticStatus.IGNORED, "Empty text")
                    return@launch
                }
            }

            val deal = outcome.deal
            val parsed = DealTextParser.parse(deal, now)
            if (parsed != null) {
                appContainer.dealRepository.saveEnrichment(parsed)
                val productKey = PriceAnalyzer.deriveProductKey(parsed)
                val latest = appContainer.priceHistoryRepository.getLatestForProduct(productKey)
                PriceAnalyzer.toObservationOrNull(parsed, latest)?.let { obs ->
                    appContainer.priceHistoryRepository.record(obs)
                }
            }

            if (!latestPrefs.alertsEnabled) return@launch

            val evaluation = DealMatcher.evaluate(deal, parsed, wishlist)
            val feedback = appContainer.dealFeedbackRepository.observeAll().first()[deal.id]?.status
            val alertDecision = AlertPolicy.decide(deal.fingerprint, evaluation, feedback, latestPrefs)
            if (alertDecision is AlertDecision.Send) {
                val sent = appContainer.notifier.showDealAlert(deal, parsed, evaluation, alertDecision.channel)
                if (sent) {
                    appContainer.userPreferencesRepository.recordAlertSent(deal.fingerprint)
                }
            }
        }
    }

    override fun onDestroy() {
        (application as ScoutApplication).appContainer.notificationDiagnostics.setListenerConnected(false)
        serviceScope.cancel()
        super.onDestroy()
    }
}
