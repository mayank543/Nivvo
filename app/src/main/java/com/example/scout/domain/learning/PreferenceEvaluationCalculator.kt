package com.example.scout.domain.learning

import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Aggregated metrics answering the feature's success criteria:
 * - Share of saved/opened/purchased/thumbed-up deals appearing in Top 10 (learned vs baseline).
 * - LLM calls per 100 deals and cache hit rate.
 * - Local classifier state and battery-efficiency proxy summary.
 */
data class EvaluationReport(
    val windowDays: Int? = null,
    val positiveInteractionsCount: Int = 0,
    val learnedTop10Count: Int = 0,
    val learnedTop10Share: Double? = null,
    val baselineComparedCount: Int = 0,
    val baselineTop10Count: Int = 0,
    val baselineTop10Share: Double? = null,
    val top10DeltaPoints: Int? = null,
    val totalEventsCount: Int = 0,
    val totalDealsCount: Int = 0,
    val totalLlmLabels: Int = 0,
    val totalNanoCalls: Int = 0,
    val totalCloudCalls: Int = 0,
    val totalCacheHits: Int = 0,
    val totalFailedCalls: Int = 0,
    val totalItemsEvaluated: Int = 0,
    val llmCallsPer100Deals: Double? = null,
    val cacheHitRate: Double? = null,
    val modelAccuracyPercent: Int? = null,
    val modelSampleCount: Int = 0,
    val batteryProfileLabel: String = "Low (local only)"
) {
    val totalLlmCalls: Int get() = totalNanoCalls + totalCloudCalls
}

object PreferenceEvaluationCalculator {

    private const val MILLIS_PER_DAY: Long = 86_400_000L
    private const val TOP_K = 10

    private val POSITIVE_TYPES = setOf(
        PreferenceEventType.SAVE,
        PreferenceEventType.PURCHASED,
        PreferenceEventType.OPEN,
        PreferenceEventType.THUMBS_UP
    )

    fun compute(
        events: List<PreferenceEvent>,
        usageRows: List<LlmUsageDaily>,
        totalDealsCount: Int,
        totalLlmLabels: Int,
        activeModel: PreferenceModelState?,
        llmFallbackEnabled: Boolean,
        llmCloudEnabled: Boolean,
        dailyCloudCap: Int,
        windowDays: Int?,
        nowEpochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): EvaluationReport {
        val cutoffMillis = windowDays?.let { nowEpochMillis - it.toLong() * MILLIS_PER_DAY }
        val cutoffDateKey = windowDays?.let {
            Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId).toLocalDate()
                .minusDays(it.toLong() - 1L)
                .toString()
        }

        val scopedEvents = if (cutoffMillis != null) {
            events.filter { it.createdAtEpochMillis >= cutoffMillis }
        } else {
            events
        }
        val scopedUsage = if (cutoffDateKey != null) {
            usageRows.filter { it.dateKey >= cutoffDateKey }
        } else {
            usageRows
        }

        val rankedPositives = scopedEvents.filter {
            it.eventType in POSITIVE_TYPES && it.rankAtEvent != null
        }
        val learnedTop10 = rankedPositives.count { (it.rankAtEvent ?: Int.MAX_VALUE) <= TOP_K }
        val learnedShare = if (rankedPositives.isNotEmpty()) {
            learnedTop10.toDouble() / rankedPositives.size.toDouble()
        } else {
            null
        }

        val withBaseline = rankedPositives.filter { it.baselineRankAtEvent != null }
        val baselineTop10 = withBaseline.count { (it.baselineRankAtEvent ?: Int.MAX_VALUE) <= TOP_K }
        val baselineShare = if (withBaseline.isNotEmpty()) {
            baselineTop10.toDouble() / withBaseline.size.toDouble()
        } else {
            null
        }
        val pairedLearnedTop10 = withBaseline.count { (it.rankAtEvent ?: Int.MAX_VALUE) <= TOP_K }
        val pairedLearnedShare = if (withBaseline.isNotEmpty()) {
            pairedLearnedTop10.toDouble() / withBaseline.size.toDouble()
        } else {
            null
        }
        val deltaPoints = if (pairedLearnedShare != null && baselineShare != null) {
            ((pairedLearnedShare - baselineShare) * 100.0).roundToInt()
        } else {
            null
        }

        val nanoCalls = scopedUsage.sumOf { it.nanoCalls }
        val cloudCalls = scopedUsage.sumOf { it.cloudCalls }
        val cacheHits = scopedUsage.sumOf { it.cacheHits }
        val failedCalls = scopedUsage.sumOf { it.failedCalls }
        val itemsEvaluated = scopedUsage.sumOf { it.itemsEvaluated }
        val totalCalls = nanoCalls + cloudCalls

        val dealDenominator = maxOf(totalDealsCount, itemsEvaluated)
        val callsPer100 = if (dealDenominator > 0) {
            (totalCalls.toDouble() / dealDenominator.toDouble()) * 100.0
        } else {
            null
        }
        val cacheDenom = cacheHits + totalCalls
        val cacheRate = if (cacheDenom > 0) {
            cacheHits.toDouble() / cacheDenom.toDouble()
        } else {
            null
        }

        val batteryLabel = when {
            !llmFallbackEnabled -> "Low — local ranking only (12h charging+idle worker)"
            !llmCloudEnabled -> "Low — on-device Nano only (charging+idle worker)"
            else -> "Low–Moderate — capped at $dailyCloudCap cloud calls/day"
        }

        return EvaluationReport(
            windowDays = windowDays,
            positiveInteractionsCount = rankedPositives.size,
            learnedTop10Count = learnedTop10,
            learnedTop10Share = learnedShare,
            baselineComparedCount = withBaseline.size,
            baselineTop10Count = baselineTop10,
            baselineTop10Share = baselineShare,
            top10DeltaPoints = deltaPoints,
            totalEventsCount = scopedEvents.size,
            totalDealsCount = totalDealsCount,
            totalLlmLabels = totalLlmLabels,
            totalNanoCalls = nanoCalls,
            totalCloudCalls = cloudCalls,
            totalCacheHits = cacheHits,
            totalFailedCalls = failedCalls,
            totalItemsEvaluated = itemsEvaluated,
            llmCallsPer100Deals = callsPer100,
            cacheHitRate = cacheRate,
            modelAccuracyPercent = activeModel?.let { (it.validationScore * 100.0).roundToInt() },
            modelSampleCount = activeModel?.sampleCount ?: 0,
            batteryProfileLabel = batteryLabel
        )
    }

    fun formatPercent(share: Double?): String =
        if (share == null) "—" else "${(share * 100.0).roundToInt()}%"

    fun todayDateKey(nowEpochMillis: Long = System.currentTimeMillis(), zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId).toLocalDate().toString()
}
