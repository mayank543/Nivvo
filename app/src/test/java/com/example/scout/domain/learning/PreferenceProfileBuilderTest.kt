package com.example.scout.domain.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenceProfileBuilderTest {

    private val dayMs = 86_400_000L

    private fun event(
        id: String,
        type: PreferenceEventType,
        scope: IntentScope,
        ageDays: Long,
        nowMs: Long,
        brand: String? = null,
        category: String? = null,
        priceBand: String? = null
    ): PreferenceEvent {
        val parts = buildList {
            brand?.let { add("\"brand\":\"$it\"") }
            category?.let { add("\"category\":\"$it\"") }
            priceBand?.let { add("\"priceBand\":\"$it\"") }
        }
        return PreferenceEvent(
            id = id,
            itemId = "deal-$id",
            fingerprint = "fp-$id",
            eventType = type,
            signalStrength = SignalStrength.STRONG,
            intentScope = scope,
            rankAtEvent = 1,
            metadataJson = "{${parts.joinToString(",")}}",
            createdAtEpochMillis = nowMs - ageDays * dayMs
        )
    }

    @Test
    fun tasteDecaysMoreSlowlyThanOneTimeNeed() {
        val now = 200L * dayMs
        val profile = PreferenceProfileBuilder.rebuild(
            events = listOf(
                event("1", PreferenceEventType.THUMBS_UP, IntentScope.TASTE, ageDays = 30, nowMs = now, brand = "Nike"),
                event("2", PreferenceEventType.THUMBS_UP, IntentScope.ONE_TIME, ageDays = 30, nowMs = now, brand = "Puma")
            ),
            nowEpochMillis = now
        )
        val nike = profile.brandWeights["Nike"] ?: 0.0
        val puma = profile.brandWeights["Puma"] ?: 0.0
        assertTrue("Expected lasting taste Nike ($nike) > one-time Puma ($puma)", nike > puma * 2.0)
    }

    @Test
    fun ignoreIsMuchWeakerThanThumbsDown() {
        val now = 100L * dayMs
        val profile = PreferenceProfileBuilder.rebuild(
            events = listOf(
                event("1", PreferenceEventType.IGNORE, IntentScope.TASTE, ageDays = 0, nowMs = now, brand = "IgnoredBrand"),
                event("2", PreferenceEventType.THUMBS_DOWN, IntentScope.TASTE, ageDays = 0, nowMs = now, brand = "DislikedBrand")
            ),
            nowEpochMillis = now
        )
        val ignored = profile.brandWeights["IgnoredBrand"] ?: 0.0
        val disliked = profile.brandWeights["DislikedBrand"] ?: 0.0
        assertTrue("IGNORE ($ignored) should be negative", ignored < 0.0)
        assertTrue("IGNORE ($ignored) must be weaker than THUMBS_DOWN ($disliked)", ignored > disliked)
        assertTrue("Expected |IGNORE| < 0.15", kotlin.math.abs(ignored) < 0.15)
    }

    @Test
    fun hiddenKeysAreExcludedAndManualOverridesWin() {
        val now = 100L * dayMs
        val profile = PreferenceProfileBuilder.rebuild(
            events = listOf(
                event("1", PreferenceEventType.THUMBS_UP, IntentScope.TASTE, ageDays = 0, nowMs = now, brand = "HiddenCo", category = "Menswear"),
                event("2", PreferenceEventType.THUMBS_DOWN, IntentScope.TASTE, ageDays = 0, nowMs = now, brand = "OverrideCo")
            ),
            nowEpochMillis = now,
            hiddenKeys = setOf("brand:HiddenCo"),
            manualOverrides = mapOf("brand:OverrideCo" to 2.0)
        )
        assertFalse(profile.brandWeights.containsKey("HiddenCo"))
        assertEquals(1.0, profile.brandWeights["OverrideCo"] ?: 0.0, 0.0001)
    }

    @Test
    fun toCompactSummaryListsTopLikedAvoidedAndPriceBands() {
        val now = 100L * dayMs
        val profile = PreferenceProfileBuilder.rebuild(
            events = listOf(
                event("1", PreferenceEventType.THUMBS_UP, IntentScope.TASTE, 0, now, brand = "Nike", category = "Shoes", priceBand = "1000_2499"),
                event("2", PreferenceEventType.THUMBS_DOWN, IntentScope.TASTE, 0, now, brand = "GenericX")
            ),
            nowEpochMillis = now
        )
        val summary = profile.toCompactSummary()
        assertTrue(summary.contains("Liked brands: Nike"))
        assertTrue(summary.contains("Avoided brands: GenericX"))
        assertTrue(summary.contains("Liked categories: Shoes"))
        assertTrue(summary.contains("Preferred price bands: 1000_2499"))
    }
}
