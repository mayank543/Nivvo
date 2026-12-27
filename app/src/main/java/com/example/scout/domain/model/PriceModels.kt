package com.example.scout.domain.model

/**
 * Immutable timestamped price observation for a conservatively identified product.
 * Only recorded when a verified positive selling price is extracted.
 */
data class PriceObservation(
    val id: String,
    val productKey: String,
    val dealId: String?,
    val title: String,
    val retailer: String?,
    val canonicalUrl: String?,
    val sellingPriceInr: Double,
    val mrpInr: Double?,
    val source: ExtractionSource,
    val observedAtEpochMillis: Long
)

enum class PriceTrend {
    DROPPING,
    RISING,
    STABLE,
    INSUFFICIENT_DATA
}

data class PriceSummary(
    val productKey: String,
    val title: String,
    val retailer: String?,
    val canonicalUrl: String?,
    val latestPriceInr: Double,
    val latestMrpInr: Double?,
    val lowestObservedInr: Double,
    val highestObservedInr: Double,
    val averageObservedInr: Double,
    val observationCount: Int,
    val trend: PriceTrend,
    val isLowestObserved: Boolean,
    val diffFromAveragePercent: Int?,
    val observations: List<PriceObservation>
)

enum class DealFeedbackStatus {
    SAVED,
    DISMISSED,
    PURCHASED
}

data class DealFeedback(
    val dealId: String,
    val status: DealFeedbackStatus,
    val updatedAtEpochMillis: Long
)
