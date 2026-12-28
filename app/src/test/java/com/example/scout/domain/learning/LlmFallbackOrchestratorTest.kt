package com.example.scout.domain.learning

import com.example.scout.data.repository.InMemoryLlmCacheRepository
import com.example.scout.data.repository.InMemoryLlmLabelRepository
import com.example.scout.data.repository.InMemoryLlmUsageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmFallbackOrchestratorTest {

    private class FakeProvider(
        override val provider: LlmProvider,
        override val modelName: String,
        private val available: Boolean,
        private val responder: (String) -> String?
    ) : LlmBatchProvider {
        var calls: Int = 0
        var lastPrompt: String = ""

        override suspend fun isAvailable(): Boolean = available

        override suspend fun evaluateBatch(prompt: String): String? {
            calls++
            lastPrompt = prompt
            return responder(prompt)
        }
    }

    @Test
    fun prefersNanoOverCloud_andReusesExactCacheOnSecondRun() = runBlocking {
        val cache = InMemoryLlmCacheRepository()
        val labels = InMemoryLlmLabelRepository()
        val usage = InMemoryLlmUsageRepository()
        val nano = FakeProvider(LlmProvider.NANO, "gemini-nano", available = true) {
            """{"items":[{"fp":"fp-1","score":80,"confidence":0.8,"reason":"Strong taste fit","brand":"Nike","category":"Shoes","gender":"Men's","tags":["running"]}]}"""
        }
        val cloud = FakeProvider(LlmProvider.GEMINI_REST, "gemini-2.5-flash-lite", available = true) {
            error("Cloud must not be called when Nano handles item")
        }
        val orchestrator = LlmFallbackOrchestrator(cache, labels, usage, nano, cloud)
        val item = SanitizedDealPayload(fingerprint = "fp-1", title = "Nike Pegasus Running Shoe")

        val first = orchestrator.run(listOf(item), "Liked brands: Nike", cloudEnabled = true, dailyCloudCap = 10, dateKey = "2026-12-28", nowEpochMillis = 1000L)
        assertEquals(1, first.nanoCallsUsed)
        assertEquals(0, first.cloudCallsUsed)
        assertEquals(1, first.labeledCount)

        val second = orchestrator.run(listOf(item), "Liked brands: Nike", cloudEnabled = true, dailyCloudCap = 10, dateKey = "2026-12-28", nowEpochMillis = 2000L)
        assertEquals(0, second.nanoCallsUsed)
        assertEquals(0, second.cloudCallsUsed)
        assertEquals(1, second.cacheHits)
        assertEquals(1, nano.calls)
        assertEquals(0, cloud.calls)
    }

    @Test
    fun tagCacheEnrichesMetadataWithoutReusingVerdict() = runBlocking {
        val cache = InMemoryLlmCacheRepository()
        val labels = InMemoryLlmLabelRepository()
        val usage = InMemoryLlmUsageRepository()
        cache.putTags(
            LlmTagCacheEntry(
                normalizedKey = DealPayloadSanitizer.tagCacheKey(
                    SanitizedDealPayload(fingerprint = "other", title = "Minimalist Navy Linen Shirt")
                ),
                brand = "Roadster",
                category = "Shirts",
                gender = "Men's",
                styleTags = listOf("linen"),
                updatedAtEpochMillis = 500L
            )
        )
        val cloud = FakeProvider(LlmProvider.GEMINI_REST, "gemini-2.5-flash-lite", available = true) { prompt ->
            assertTrue("Tag cache should enrich brand in prompt", prompt.contains("\"brand\":\"Roadster\""))
            """{"items":[{"fp":"fp-new","score":42,"confidence":0.6,"reason":"Uncertain price"}]}"""
        }
        val orchestrator = LlmFallbackOrchestrator(cache, labels, usage, nanoProvider = null, cloudProvider = cloud)
        val summary = orchestrator.run(
            candidates = listOf(SanitizedDealPayload(fingerprint = "fp-new", title = "Minimalist Navy Linen Shirt")),
            preferenceSummary = "No strong tastes yet",
            cloudEnabled = true,
            dailyCloudCap = 5,
            dateKey = "2026-12-28",
            nowEpochMillis = 1000L
        )
        assertEquals(0, summary.cacheHits)
        assertEquals(1, summary.cloudCallsUsed)
        assertEquals(42.0, labels.observeAll().first()["fp-new"]!!.score, 0.001)
    }

    @Test
    fun enforcesDailyCloudCapAndMarksCappedOut() = runBlocking {
        val cache = InMemoryLlmCacheRepository()
        val labels = InMemoryLlmLabelRepository()
        val usage = InMemoryLlmUsageRepository()
        usage.increment(dateKey = "2026-12-28", cloudCalls = 5)

        val cloud = FakeProvider(LlmProvider.GEMINI_REST, "gemini-2.5-flash-lite", available = true) {
            error("Should not call cloud when cap reached")
        }
        val orchestrator = LlmFallbackOrchestrator(cache, labels, usage, nanoProvider = null, cloudProvider = cloud)
        val summary = orchestrator.run(
            candidates = listOf(SanitizedDealPayload(fingerprint = "fp-x", title = "Cotton Tee")),
            preferenceSummary = "No strong tastes yet",
            cloudEnabled = true,
            dailyCloudCap = 5,
            dateKey = "2026-12-28",
            nowEpochMillis = 1000L
        )
        assertTrue(summary.cappedOut)
        assertEquals(0, summary.cloudCallsUsed)
        assertEquals(0, cloud.calls)
    }

    @Test
    fun cloudDisabledSkipsCloudProvider() = runBlocking {
        val cache = InMemoryLlmCacheRepository()
        val labels = InMemoryLlmLabelRepository()
        val usage = InMemoryLlmUsageRepository()
        val cloud = FakeProvider(LlmProvider.GEMINI_REST, "gemini-2.5-flash-lite", available = true) {
            error("Should not call cloud when disabled")
        }
        val orchestrator = LlmFallbackOrchestrator(cache, labels, usage, nanoProvider = null, cloudProvider = cloud)
        val summary = orchestrator.run(
            candidates = listOf(SanitizedDealPayload(fingerprint = "fp-x", title = "Cotton Tee")),
            preferenceSummary = "No strong tastes yet",
            cloudEnabled = false,
            dailyCloudCap = 10,
            dateKey = "2026-12-28",
            nowEpochMillis = 1000L
        )
        assertFalse(summary.cappedOut)
        assertEquals(0, summary.cloudCallsUsed)
        assertEquals(0, cloud.calls)
    }
}
