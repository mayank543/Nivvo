package com.example.scout.domain.pricing

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.PriceObservation
import com.example.scout.domain.model.PriceSummary
import com.example.scout.domain.model.PriceTrend
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin price history analyzer.
 *
 * Groups only conservatively identical products (canonical URL or exact retailer+title).
 * Never claims an all-time low; marks lowest-observed only with at least 3 observations.
 */
object PriceAnalyzer {

    const val MIN_OBSERVATIONS_FOR_LOWEST_BADGE = 3
    private const val STABLE_DELTA_THRESHOLD = 0.02
    const val DUPLICATE_WINDOW_MS = 10 * 60 * 1_000L

    fun deriveProductKey(product: ExtractedProduct): String {
        val canonicalUrl = product.canonicalUrl?.let { DealFingerprinter.normalizeUrl(it) }
        if (!canonicalUrl.isNullOrBlank()) {
            return "url:$canonicalUrl"
        }
        val cleanTitle = product.title?.trim()?.lowercase()?.replace(Regex("""\s+"""), " ")
        if (!cleanTitle.isNullOrBlank()) {
            val retailer = product.retailer?.trim()?.lowercase().orEmpty()
            return "title:$retailer|$cleanTitle"
        }
        return "deal:${product.dealId}"
    }

    fun toObservationOrNull(
        product: ExtractedProduct,
        latestExistingForKey: PriceObservation? = null
    ): PriceObservation? {
        val price = product.sellingPriceInr ?: return null
        if (price <= 0.0) return null

        val key = deriveProductKey(product)
        if (latestExistingForKey != null &&
            latestExistingForKey.productKey == key &&
            abs(latestExistingForKey.sellingPriceInr - price) < 0.01 &&
            latestExistingForKey.mrpInr == product.mrpInr &&
            abs(product.extractedAtEpochMillis - latestExistingForKey.observedAtEpochMillis) <= DUPLICATE_WINDOW_MS
        ) {
            return null
        }

        return PriceObservation(
            id = UUID.randomUUID().toString(),
            productKey = key,
            dealId = product.dealId,
            title = product.title?.takeIf { it.isNotBlank() } ?: product.retailer ?: "Tracked product",
            retailer = product.retailer,
            canonicalUrl = product.canonicalUrl,
            sellingPriceInr = price,
            mrpInr = product.mrpInr,
            source = product.source,
            observedAtEpochMillis = product.extractedAtEpochMillis
        )
    }

    fun summarize(observations: List<PriceObservation>): List<PriceSummary> {
        if (observations.isEmpty()) return emptyList()

        return observations
            .groupBy { it.productKey }
            .values
            .map { group ->
                val sortedDesc = group.sortedByDescending { it.observedAtEpochMillis }
                val latest = sortedDesc.first()
                val prices = sortedDesc.map { it.sellingPriceInr }
                val minPrice = prices.min()
                val maxPrice = prices.max()
                val avgPrice = prices.average()
                val count = sortedDesc.size

                val trend = if (count < 2) {
                    PriceTrend.INSUFFICIENT_DATA
                } else {
                    val previous = sortedDesc[1].sellingPriceInr
                    val ratio = (latest.sellingPriceInr - previous) / previous
                    when {
                        abs(ratio) <= STABLE_DELTA_THRESHOLD -> PriceTrend.STABLE
                        ratio < 0.0 -> PriceTrend.DROPPING
                        else -> PriceTrend.RISING
                    }
                }

                val diffFromAvgPercent = if (count >= 2 && avgPrice > 0.0) {
                    (((latest.sellingPriceInr - avgPrice) / avgPrice) * 100.0).roundToInt()
                } else {
                    null
                }

                val isLowestObserved = count >= MIN_OBSERVATIONS_FOR_LOWEST_BADGE &&
                    latest.sellingPriceInr <= minPrice + 0.01

                PriceSummary(
                    productKey = latest.productKey,
                    title = latest.title,
                    retailer = latest.retailer,
                    canonicalUrl = latest.canonicalUrl,
                    latestPriceInr = latest.sellingPriceInr,
                    latestMrpInr = latest.mrpInr,
                    lowestObservedInr = minPrice,
                    highestObservedInr = maxPrice,
                    averageObservedInr = avgPrice,
                    observationCount = count,
                    trend = trend,
                    isLowestObserved = isLowestObserved,
                    diffFromAveragePercent = diffFromAvgPercent,
                    observations = sortedDesc
                )
            }
            .sortedByDescending { it.observations.first().observedAtEpochMillis }
    }
}
