package com.example.scout.domain.learning

import com.example.scout.domain.extraction.DealEntities
import com.example.scout.domain.taxonomy.ProductDomain
import java.util.UUID

enum class PreferenceEventType {
    SAVE,
    UNSAVE,
    OPEN,
    DISMISS,
    IGNORE,
    THUMBS_UP,
    THUMBS_DOWN,
    PURCHASED,
    ARCHIVE,
    RESTORE
}

enum class SignalStrength {
    STRONG,
    MEDIUM,
    WEAK
}

enum class IntentScope {
    TASTE,
    ONE_TIME
}

/**
 * Immutable append-only signal recorded when the user reacts to a deal or shared item.
 * Stores structured feature snapshots only — never raw notification text.
 */
data class PreferenceEvent(
    val id: String,
    val itemId: String,
    val fingerprint: String,
    val eventType: PreferenceEventType,
    val signalStrength: SignalStrength,
    val intentScope: IntentScope,
    val rankAtEvent: Int? = null,
    val baselineRankAtEvent: Int? = null,
    val metadataJson: String = "{}",
    val createdAtEpochMillis: Long
)

object PreferenceEventFactory {

    fun create(
        itemId: String,
        fingerprint: String,
        eventType: PreferenceEventType,
        entities: DealEntities?,
        title: String? = null,
        rankAtEvent: Int? = null,
        baselineRankAtEvent: Int? = rankAtEvent,
        nowEpochMillis: Long
    ): PreferenceEvent {
        val (strength, scope) = defaultWeightAndScope(eventType)
        return PreferenceEvent(
            id = UUID.randomUUID().toString(),
            itemId = itemId,
            fingerprint = fingerprint,
            eventType = eventType,
            signalStrength = strength,
            intentScope = scope,
            rankAtEvent = rankAtEvent,
            baselineRankAtEvent = baselineRankAtEvent,
            metadataJson = buildMetadataJson(entities, title),
            createdAtEpochMillis = nowEpochMillis
        )
    }

    fun defaultWeightAndScope(eventType: PreferenceEventType): Pair<SignalStrength, IntentScope> =
        when (eventType) {
            PreferenceEventType.THUMBS_UP -> SignalStrength.STRONG to IntentScope.TASTE
            PreferenceEventType.THUMBS_DOWN -> SignalStrength.STRONG to IntentScope.TASTE
            PreferenceEventType.SAVE -> SignalStrength.STRONG to IntentScope.ONE_TIME
            PreferenceEventType.UNSAVE -> SignalStrength.MEDIUM to IntentScope.ONE_TIME
            PreferenceEventType.PURCHASED -> SignalStrength.STRONG to IntentScope.ONE_TIME
            PreferenceEventType.DISMISS -> SignalStrength.STRONG to IntentScope.ONE_TIME
            PreferenceEventType.OPEN -> SignalStrength.MEDIUM to IntentScope.TASTE
            PreferenceEventType.ARCHIVE -> SignalStrength.WEAK to IntentScope.ONE_TIME
            PreferenceEventType.RESTORE -> SignalStrength.WEAK to IntentScope.ONE_TIME
            PreferenceEventType.IGNORE -> SignalStrength.WEAK to IntentScope.TASTE
        }

    fun buildMetadataJson(entities: DealEntities?, title: String?): String {
        val fields = linkedMapOf<String, Any?>()
        title?.trim()?.takeIf { it.isNotEmpty() }?.let { fields["title"] = it.take(120) }
        entities?.brand?.let { fields["brand"] = it }
        entities?.taxonomy?.takeIf { it.domain != ProductDomain.UNKNOWN }?.let {
            fields["domain"] = it.domain.label
            fields["category"] = it.path
        }
        entities?.gender?.let { fields["gender"] = it.name }
        entities?.retailer?.let { fields["retailer"] = it }
        entities?.saleType?.let { fields["saleType"] = it }
        entities?.sellingPriceInr?.let { fields["priceBand"] = priceBandFor(it) }
        entities?.discountPercent?.let { fields["discountBand"] = discountBandFor(it) }

        return buildString {
            append('{')
            fields.entries.forEachIndexed { idx, (key, value) ->
                if (idx > 0) append(',')
                append('"').append(escapeJson(key)).append("\":")
                when (value) {
                    is Number -> append(value)
                    else -> append('"').append(escapeJson(value.toString())).append('"')
                }
            }
            append('}')
        }
    }

    fun priceBandFor(priceInr: Double): String = when {
        priceInr < 500.0 -> "under_500"
        priceInr < 1_000.0 -> "500_999"
        priceInr < 2_000.0 -> "1000_1999"
        priceInr < 4_000.0 -> "2000_3999"
        else -> "4000_plus"
    }

    fun discountBandFor(discountPercent: Int): String = when {
        discountPercent < 20 -> "under_20"
        discountPercent < 40 -> "20_39"
        discountPercent < 60 -> "40_59"
        else -> "60_plus"
    }

    private fun escapeJson(value: String): String = buildString(value.length + 4) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(' ') else append(ch)
            }
        }
    }
}
