package com.example.scout.data.ingestion

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.scout.ScoutApplication
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Lightweight, privacy-conscious NotificationListenerService.
 *
 * Strictly checks the cached allowlist before reading any notification extras,
 * ignores unrelated personal apps, and performs all database writes off the main thread.
 * No notification contents are logged or transmitted off-device.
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
            appContainer.ingestRawDealUseCase(
                source = DealSource.NOTIFICATION,
                rawTitle = candidate.rawTitle,
                rawText = candidate.rawText,
                sourcePackage = candidate.sourcePackage
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
