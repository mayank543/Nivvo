package com.example.scout.data.ingestion

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat

object NotificationAccessHelper {

    fun listenerComponentName(context: Context): ComponentName =
        ComponentName(context, ScoutNotificationListenerService::class.java)

    fun isAccessGranted(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)

    /**
     * Opens Scout's direct Notification Access page on Android 11+, falling back to
     * the general Notification Access list on older versions or OEM ROMs.
     */
    fun openNotificationListenerSettings(context: Context) {
        val openedDetail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                    putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        listenerComponentName(context).flattenToString()
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.isSuccess
        } else {
            false
        }

        if (!openedDetail) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }

    /**
     * Opens Scout's App Info page so Android 13+ sideloaded users can tap
     * "Allow restricted settings" in the overflow menu.
     */
    fun openAppInfoSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Asks Android to rebind Scout's NotificationListenerService when access is already granted
     * (helpful right after enabling permission or reinstalling an updated debug APK).
     */
    fun requestRebind(context: Context) {
        runCatching {
            NotificationListenerService.requestRebind(listenerComponentName(context))
        }
    }
}
