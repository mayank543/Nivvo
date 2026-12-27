package com.example.scout.domain.pricing

import com.example.scout.data.local.db.RoomConverters
import com.example.scout.data.local.db.toDomain
import com.example.scout.data.local.db.toEntity
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.PriceObservation
import com.example.scout.domain.model.PriceTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceAnalyzerTest {

    @Test
    fun deriveProductKey_prefersCanonicalUrlAndAvoidsMergingDifferentProducts() {
        val a = product("d1", "Shorts", "Flipkart", 899.0, "https://www.flipkart.com/p/1?utm_source=tg")
        val b = product("d2", "Shorts different title", "Flipkart", 799.0, "https://www.flipkart.com/p/1?ref=x")
        val c = product("d3", "Shorts", "Flipkart", 899.0, null)
        val d = product("d4", "Shorts", "Amazon India", 899.0, null)

        assertEquals(PriceAnalyzer.deriveProductKey(a), PriceAnalyzer.deriveProductKey(b))
        assertNotEquals(PriceAnalyzer.deriveProductKey(c), PriceAnalyzer.deriveProductKey(d))
    }

    @Test
    fun toObservationOrNull_skipsMissingPriceAndRecentDuplicate() {
        val noPrice = product("d1", "Shorts", "Flipkart", null, "https://www.flipkart.com/p/1")
        assertNull(PriceAnalyzer.toObservationOrNull(noPrice))

        val first = PriceAnalyzer.toObservationOrNull(
            product("d1", "Shorts", "Flipkart", 899.0, "https://www.flipkart.com/p/1", time = 1_000L)
        )
        assertNotNull(first)

        // Same price within 10 minutes -> skipped.
        val dup = PriceAnalyzer.toObservationOrNull(
            product("d1", "Shorts", "Flipkart", 899.0, "https://www.flipkart.com/p/1", time = 60_000L),
            latestExistingForKey = first
        )
        assertNull(dup)

        // Different price within 10 minutes -> recorded.
        val dropped = PriceAnalyzer.toObservationOrNull(
            product("d1", "Shorts", "Flipkart", 799.0, "https://www.flipkart.com/p/1", time = 60_000L),
            latestExistingForKey = first
        )
        assertNotNull(dropped)
    }

    @Test
    fun summarize_requiresThreeSightingsForLowestObservedBadge() {
        val twoObs = listOf(
            obs("1", 1000.0, 1_000L),
            obs("2", 800.0, 2_000L)
        )
        val summaryTwo = PriceAnalyzer.summarize(twoObs).single()
        assertEquals(PriceTrend.DROPPING, summaryTwo.trend)
        assertFalse(summaryTwo.isLowestObserved)

        val threeObs = twoObs + obs("3", 750.0, 3_000L)
        val summaryThree = PriceAnalyzer.summarize(threeObs).single()
        assertEquals(PriceTrend.DROPPING, summaryThree.trend)
        assertTrue(summaryThree.isLowestObserved)
        assertEquals(750.0, summaryThree.lowestObservedInr, 0.01)
        assertEquals(1000.0, summaryThree.highestObservedInr, 0.01)
    }

    @Test
    fun summarize_smallDeltaIsStable_singleObservationIsInsufficient() {
        val single = PriceAnalyzer.summarize(listOf(obs("1", 1000.0, 1_000L))).single()
        assertEquals(PriceTrend.INSUFFICIENT_DATA, single.trend)
        assertNull(single.diffFromAveragePercent)

        val stable = PriceAnalyzer.summarize(
            listOf(obs("1", 1000.0, 1_000L), obs("2", 990.0, 2_000L))
        ).single()
        assertEquals(PriceTrend.STABLE, stable.trend)
    }

    @Test
    fun entityRoundTrip_andFeedbackConverter() {
        val observation = obs("obs-1", 899.0, 123_456L)
        assertEquals(observation, observation.toEntity().toDomain())

        val converters = RoomConverters()
        assertEquals(DealFeedbackStatus.SAVED, converters.decodeFeedbackStatus("UNKNOWN"))
        assertEquals("PURCHASED", converters.encodeFeedbackStatus(DealFeedbackStatus.PURCHASED))
    }

    private fun product(
        dealId: String,
        title: String,
        retailer: String,
        price: Double?,
        url: String?,
        time: Long = 1_000L
    ) = ExtractedProduct(
        dealId = dealId,
        title = title,
        retailer = retailer,
        sellingPriceInr = price,
        canonicalUrl = url,
        source = ExtractionSource.JSON_LD,
        confidence = ExtractionConfidence.HIGH,
        provenance = "test",
        extractedAtEpochMillis = time
    )

    private fun obs(id: String, price: Double, time: Long) = PriceObservation(
        id = id,
        productKey = "url:https://www.decathlon.in/p/1",
        dealId = "d1",
        title = "Running Shorts",
        retailer = "Decathlon India",
        canonicalUrl = "https://www.decathlon.in/p/1",
        sellingPriceInr = price,
        mrpInr = 1500.0,
        source = ExtractionSource.JSON_LD,
        observedAtEpochMillis = time
    )
}
