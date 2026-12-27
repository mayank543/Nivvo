package com.example.scout.data.ingestion

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.MonitoredApp

data class NotificationSnapshot(
    val packageName: String,
    val isOngoing: Boolean,
    val isGroupSummary: Boolean,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String? = null
)

data class FilteredDealNotification(
    val sourcePackage: String,
    val rawTitle: String?,
    val rawText: String
)

/**
 * Pure Kotlin privacy-first filter deciding whether a notification should be
 * captured as a candidate deal.
 *
 * Unrelated packages are rejected immediately before inspecting any text.
 */
object NotificationFilter {

    private val TELEGRAM_NOISE_PATTERNS = listOf(
        "missed call",
        "incoming call",
        "outgoing call",
        "voice call",
        "video call",
        "is typing",
        "joined telegram",
        "pinned a message"
    )

    private val DEAL_SIGNAL_REGEX = Regex(
        pattern = """(₹|rs\.?\s?\d|inr\s?\d|\d{1,2}\s?%\s?off|off\s+on|price\s+drop|lowest\s+price|deal|loot|discount|coupon|promo\s*code|mrp|sale\b|offer\b|flat\s+\d|buy\s+now|under\s+(₹|rs\.?\s?)?\d)""",
        option = RegexOption.IGNORE_CASE
    )

    private val TRANSACTIONAL_NOISE_REGEX = Regex(
        pattern = """(\botp\b|verification\s+code|one[- ]time\s+password|order\s+(placed|confirmed|delivered|cancelled|shipped)|out\s+for\s+delivery|arriving\s+today|has\s+been\s+delivered|refund\s+(initiated|processed|completed))""",
        option = RegexOption.IGNORE_CASE
    )

    fun evaluate(
        snapshot: NotificationSnapshot,
        ingestionEnabled: Boolean,
        monitoredPackages: Set<String>
    ): FilteredDealNotification? {
        if (!ingestionEnabled) return null
        if (snapshot.packageName !in monitoredPackages) return null
        if (snapshot.isOngoing || snapshot.isGroupSummary) return null

        val rawTitle = buildTitle(snapshot.title, snapshot.subText)
        val rawBody = sequenceOf(snapshot.bigText, snapshot.text)
            .mapNotNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .firstOrNull()
            ?: return null

        val combinedLower = listOfNotNull(rawTitle, rawBody).joinToString(" ").lowercase()
        val hasUrl = DealFingerprinter.extractFirstUrl(rawBody) != null ||
            (rawTitle != null && DealFingerprinter.extractFirstUrl(rawTitle) != null)
        val hasDealSignal = hasUrl || DEAL_SIGNAL_REGEX.containsMatchIn(combinedLower)

        if (snapshot.packageName == MonitoredApp.TELEGRAM.packageName) {
            if (TELEGRAM_NOISE_PATTERNS.any { combinedLower.contains(it) }) return null
            // Protect personal Telegram chats: only capture channel/message notifications
            // that contain a link or explicit shopping/price/discount signal.
            if (!hasDealSignal) return null
        } else {
            // For allowlisted shopping apps, skip pure order/OTP/delivery alerts unless
            // they also carry an offer link or deal keyword.
            if (TRANSACTIONAL_NOISE_REGEX.containsMatchIn(combinedLower) && !hasDealSignal) {
                return null
            }
        }

        return FilteredDealNotification(
            sourcePackage = snapshot.packageName,
            rawTitle = rawTitle,
            rawText = rawBody
        )
    }

    private fun buildTitle(title: String?, subText: String?): String? {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSub = subText?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            cleanTitle != null && cleanSub != null && !cleanTitle.equals(cleanSub, ignoreCase = true) ->
                "$cleanTitle ($cleanSub)"
            cleanTitle != null -> cleanTitle
            else -> cleanSub
        }
    }
}
