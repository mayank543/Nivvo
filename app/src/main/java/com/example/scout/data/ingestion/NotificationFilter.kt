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

sealed interface NotificationFilterDecision {
    data class Capture(val candidate: FilteredDealNotification) : NotificationFilterDecision
    data class Skip(val reason: String) : NotificationFilterDecision
}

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
    ): FilteredDealNotification? =
        (evaluateWithReason(snapshot, ingestionEnabled, monitoredPackages) as? NotificationFilterDecision.Capture)
            ?.candidate

    fun evaluateWithReason(
        snapshot: NotificationSnapshot,
        ingestionEnabled: Boolean,
        monitoredPackages: Set<String>
    ): NotificationFilterDecision {
        if (!ingestionEnabled) {
            return NotificationFilterDecision.Skip("Capture toggle is off")
        }
        if (snapshot.packageName !in monitoredPackages) {
            return NotificationFilterDecision.Skip("App not monitored")
        }
        if (snapshot.isOngoing) {
            return NotificationFilterDecision.Skip("Ongoing notification")
        }
        if (snapshot.isGroupSummary) {
            return NotificationFilterDecision.Skip("Group summary wrapper")
        }

        val rawTitle = buildTitle(snapshot.title, snapshot.subText)
        val rawBody = sequenceOf(snapshot.bigText, snapshot.text)
            .mapNotNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .firstOrNull()
            ?: return NotificationFilterDecision.Skip("Empty notification text")

        val combinedLower = listOfNotNull(rawTitle, rawBody).joinToString(" ").lowercase()
        val hasUrl = DealFingerprinter.extractFirstUrl(rawBody) != null ||
            (rawTitle != null && DealFingerprinter.extractFirstUrl(rawTitle) != null)
        val hasDealSignal = hasUrl || DEAL_SIGNAL_REGEX.containsMatchIn(combinedLower)

        if (snapshot.packageName == MonitoredApp.TELEGRAM.packageName) {
            if (TELEGRAM_NOISE_PATTERNS.any { combinedLower.contains(it) }) {
                return NotificationFilterDecision.Skip("Telegram call/system alert")
            }
            if (!hasDealSignal) {
                return NotificationFilterDecision.Skip("No link or deal signal (personal chat)")
            }
        } else {
            if (TRANSACTIONAL_NOISE_REGEX.containsMatchIn(combinedLower) && !hasDealSignal) {
                return NotificationFilterDecision.Skip("Order/OTP/delivery alert")
            }
        }

        return NotificationFilterDecision.Capture(
            FilteredDealNotification(
                sourcePackage = snapshot.packageName,
                rawTitle = rawTitle,
                rawText = rawBody
            )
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
