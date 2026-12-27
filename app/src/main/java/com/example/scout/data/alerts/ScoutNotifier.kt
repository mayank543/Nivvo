package com.example.scout.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.scout.MainActivity
import com.example.scout.R
import com.example.scout.domain.alerts.AlertPriorityChannel
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.RawDealInput
import kotlin.math.roundToInt

/**
 * Posts concise, deduplicated local Android alerts for worthwhile deal matches.
 */
class ScoutNotifier(
    private val context: Context
) {
    init {
        ensureChannels()
    }

    fun hasNotificationPermission(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showDealAlert(
        deal: RawDealInput,
        enrichment: ExtractedProduct?,
        evaluation: DealEvaluation,
        channel: AlertPriorityChannel
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannels()

        val channelId = when (channel) {
            AlertPriorityChannel.HIGH -> CHANNEL_BUY_NOW
            AlertPriorityChannel.STANDARD -> CHANNEL_WORTH_CONSIDERING
        }
        val priority = when (channel) {
            AlertPriorityChannel.HIGH -> NotificationCompat.PRIORITY_HIGH
            AlertPriorityChannel.STANDARD -> NotificationCompat.PRIORITY_DEFAULT
        }

        val verdictPrefix = when (evaluation.verdict) {
            OpportunityVerdict.BUY_NOW -> "Buy now"
            OpportunityVerdict.WORTH_CONSIDERING -> "Worth considering"
            else -> "Scout match"
        }
        val itemTitle = enrichment?.title ?: deal.rawTitle ?: deal.rawText.take(60)
        val pricePart = enrichment?.sellingPriceInr?.let { " — ₹${it.roundToInt()}" }.orEmpty()
        val contentTitle = "$verdictPrefix$pricePart"
        val contentBody = buildString {
            append(itemTitle)
            if (evaluation.reasons.isNotEmpty()) {
                append('\n')
                append(evaluation.explanation)
            }
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            deal.fingerprint.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_scout)
            .setContentTitle(contentTitle)
            .setContentText(itemTitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentBody))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        return try {
            NotificationManagerCompat.from(context).notify(deal.fingerprint.hashCode(), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val buyNow = NotificationChannel(
            CHANNEL_BUY_NOW,
            context.getString(R.string.channel_buy_now_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_buy_now_desc)
        }
        val worthConsidering = NotificationChannel(
            CHANNEL_WORTH_CONSIDERING,
            context.getString(R.string.channel_worth_considering_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_worth_considering_desc)
        }
        manager.createNotificationChannel(buyNow)
        manager.createNotificationChannel(worthConsidering)
    }

    companion object {
        const val CHANNEL_BUY_NOW = "scout_buy_now"
        const val CHANNEL_WORTH_CONSIDERING = "scout_worth_considering"
    }
}
