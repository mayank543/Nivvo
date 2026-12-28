package com.example.scout.domain.learning

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenceEvaluationCalculatorTest {

    private val dayMs = 86_400_000L

    private fun event(
        id: String,
        type: PreferenceEventType,
        rank: Int?,
        baselineRank: Int?,
        ageDays: Long,
        nowMs: Long
    ) = PreferenceEvent(
        id = id,
        itemId = "d-$id",
        fingerprint = "fp-$id",
        eventType = type,
        signalStrength = SignalStrength.STRONG,
        intentScope = IntentScope.TASTE,
        rankAtEvent = rank,
        baselineRankAtEvent = baselineRank,
        metadataJson = "{}",
        createdAtEpochMillis = nowMs - ageDays * dayMs
    )

    @Test
    fun computesTop10ShareAndDeltaAgainstBaseline() {
        val now = 1_767_000_000_000L // fixed UTC timestamp
        val events = listOf(
            event("1", PreferenceEventType.SAVE, rank = 2, baselineRank = 14, ageDays = 1, nowMs = now),
            event("2", PreferenceEventType.OPEN, rank = 7, baselineRank = 12, ageDays = 2, nowMs = now),
            event("3", PreferenceEventType.THUMBS_UP, rank = 11, baselineRank = 15, ageDays = 3, nowMs = now),
            event("4", PreferenceEventType.PURCHASED, rank = 4, baselineRank = 3, ageDays = 4, nowMs = now),
            // Ignored/dismissed events must not count as positive interactions.
            event("5", PreferenceEventType.DISMISS, rank = 1, baselineRank = 1, ageDays = 1, nowMs = now)
        )
        val report = PreferenceEvaluationCalculator.compute(
            events = events,
            usageRows = emptyList(),
            totalDealsCount = 40,
            totalLlmLabels = 6,
            activeModel = null,
            llmFallbackEnabled = false,
            llmCloudEnabled = false,
            dailyCloudCap = 20,
            windowDays = 7,
            nowEpochMillis = now,
            zoneId = ZoneOffset.UTC
        )
        assertEquals(4, report.positiveInteractionsCount)
        assertEquals(3, report.learnedTop10Count)
        assertEquals(0.75, report.learnedTop10Share!!, 0.001)
        assertEquals(1, report.baselineTop10Count)
        assertEquals(0.25, report.baselineTop10Share!!, 0.001)
        assertEquals(50, report.top10DeltaPoints)
    }

    @Test
    fun computesLlmCallsPer100DealsCacheHitRateAndRespectsWindow() {
        val now = 1_767_000_000_000L
        val today = PreferenceEvaluationCalculator.todayDateKey(now, ZoneOffset.UTC)
        val report = PreferenceEvaluationCalculator.compute(
            events = listOf(
                event("recent", PreferenceEventType.OPEN, rank = 1, baselineRank = 5, ageDays = 1, nowMs = now),
                event("old", PreferenceEventType.OPEN, rank = 20, baselineRank = 20, ageDays = 20, nowMs = now)
            ),
            usageRows = listOf(
                LlmUsageDaily(dateKey = today, nanoCalls = 3, cloudCalls = 2, cacheHits = 15, failedCalls = 1, itemsEvaluated = 50),
                LlmUsageDaily(dateKey = "2020-01-01", nanoCalls = 99, cloudCalls = 99, cacheHits = 0, failedCalls = 0, itemsEvaluated = 100)
            ),
            totalDealsCount = 25,
            totalLlmLabels = 12,
            activeModel = PreferenceModelState("m1", ModelKind.CLASSIFIER, "{}", 0.82, 24, true, now),
            llmFallbackEnabled = true,
            llmCloudEnabled = true,
            dailyCloudCap = 20,
            windowDays = 7,
            nowEpochMillis = now,
            zoneId = ZoneOffset.UTC
        )
        assertEquals(1, report.positiveInteractionsCount)
        assertEquals(5, report.totalLlmCalls)
        assertEquals(10.0, report.llmCallsPer100Deals!!, 0.001) // 5 / max(25,50) * 100
        assertEquals(0.75, report.cacheHitRate!!, 0.001) // 15 / (15 + 5)
        assertEquals(82, report.modelAccuracyPercent)
        assertTrue(report.batteryProfileLabel.contains("capped at 20"))
    }

    @Test
    fun emptyInputsReturnNullRatiosWithoutNaN() {
        val report = PreferenceEvaluationCalculator.compute(
            events = emptyList(),
            usageRows = emptyList(),
            totalDealsCount = 0,
            totalLlmLabels = 0,
            activeModel = null,
            llmFallbackEnabled = false,
            llmCloudEnabled = false,
            dailyCloudCap = 20,
            windowDays = null,
            nowEpochMillis = 1_000_000L,
            zoneId = ZoneOffset.UTC
        )
        assertNull(report.learnedTop10Share)
        assertNull(report.baselineTop10Share)
        assertNull(report.top10DeltaPoints)
        assertNull(report.llmCallsPer100Deals)
        assertNull(report.cacheHitRate)
        assertEquals("—", PreferenceEvaluationCalculator.formatPercent(report.learnedTop10Share))
    }
}
