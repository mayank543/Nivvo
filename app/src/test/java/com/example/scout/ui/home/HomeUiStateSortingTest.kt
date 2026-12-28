package com.example.scout.ui.home

import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.RawDealInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeUiStateSortingTest {

    @Test
    fun defaultsToRelevantFilterAndConfidenceSort() {
        val state = HomeUiState()
        assertEquals(DealFeedFilter.RELEVANT, state.filter)
        assertEquals(DealSortOption.CONFIDENCE, state.sortOption)
    }

    @Test
    fun sortItems_ordersByConfidencePriceDiscountAndNewest_withNullsLast() {
        val highExpensiveOld = item("a", verdict = OpportunityVerdict.BUY_NOW, score = 90, confidence = ExtractionConfidence.HIGH, price = 1500.0, discount = 20, time = 100L)
        val mediumCheapMid = item("b", verdict = OpportunityVerdict.BUY_NOW, score = 70, confidence = ExtractionConfidence.MEDIUM, price = 700.0, discount = 50, time = 200L)
        val noPriceNew = item("c", verdict = OpportunityVerdict.KEEP_WATCHING, score = 40, confidence = ExtractionConfidence.LOW, price = null, discount = null, time = 300L)

        val all = listOf(noPriceNew, mediumCheapMid, highExpensiveOld)

        assertEquals(listOf("a", "b", "c"), HomeUiState.sortItems(all, DealSortOption.CONFIDENCE, nowEpochMillis = 300L).map { it.deal.id })
        assertEquals(listOf("b", "a", "c"), HomeUiState.sortItems(all, DealSortOption.PRICE_LOW_TO_HIGH).map { it.deal.id })
        assertEquals(listOf("b", "a", "c"), HomeUiState.sortItems(all, DealSortOption.DISCOUNT_HIGH_TO_LOW).map { it.deal.id })
        assertEquals(listOf("c", "b", "a"), HomeUiState.sortItems(all, DealSortOption.NEWEST).map { it.deal.id })
    }

    @Test
    fun relevantAndOtherTabsAreDisjoint() {
        val relevant = item("rel", verdict = OpportunityVerdict.BUY_NOW, score = 90)
        val other = item("oth", verdict = OpportunityVerdict.NOT_RELEVANT, score = 0)
        val stateRelevant = HomeUiState(allItems = listOf(relevant, other), filter = DealFeedFilter.RELEVANT)
        val stateOther = stateRelevant.copy(filter = DealFeedFilter.OTHER)

        assertEquals(1, stateRelevant.relevantCount)
        assertEquals(1, stateRelevant.otherCount)
        assertEquals(listOf("rel"), stateRelevant.visibleItems.map { it.deal.id })
        assertEquals(listOf("oth"), stateOther.visibleItems.map { it.deal.id })
    }

    @Test
    fun staleIgnoredDealSinksBelowFreshDeal() {
        val now = 1_766_900_000_000L
        val staleHrx = item("hrx-old", verdict = OpportunityVerdict.BUY_NOW, score = 90, time = now - 28L * 3_600_000L)
        val freshPick = item("fresh", verdict = OpportunityVerdict.WORTH_CONSIDERING, score = 75, time = now - 1L * 3_600_000L)

        val sorted = HomeUiState.sortItems(listOf(staleHrx, freshPick), DealSortOption.CONFIDENCE, nowEpochMillis = now)
        assertEquals(listOf("fresh", "hrx-old"), sorted.map { it.deal.id })

        val state = HomeUiState(allItems = listOf(staleHrx, freshPick), nowEpochMillis = now)
        assertEquals("fresh", state.bestBuyNow?.deal?.id)
    }

    @Test
    fun displayTitle_stripsUrlsAndFallsBackCleanly() {
        val dealWithOnlyUrl = item(
            id = "u",
            rawTitle = null,
            rawText = "https://www.myntra.com/shorts/123",
            url = "https://www.myntra.com/shorts/123"
        )
        assertEquals("Product from myntra.com", dealWithOnlyUrl.displayTitle)
        assertEquals("https://www.myntra.com/shorts/123", dealWithOnlyUrl.openableUrl)

        val unsafe = item(id = "bad", url = "javascript:alert(1)")
        assertNull(unsafe.openableUrl)
    }

    private fun item(
        id: String,
        verdict: OpportunityVerdict = OpportunityVerdict.WORTH_CONSIDERING,
        score: Int = 50,
        confidence: ExtractionConfidence = ExtractionConfidence.MEDIUM,
        price: Double? = 999.0,
        discount: Int? = 30,
        time: Long = 100L,
        rawTitle: String? = "Item $id",
        rawText: String = "Item $id details",
        url: String? = "https://www.decathlon.in/p/$id"
    ) = DealFeedItem(
        deal = RawDealInput(
            id = id,
            source = DealSource.NOTIFICATION,
            rawTitle = rawTitle,
            rawText = rawText,
            extractedUrl = url,
            normalizedUrl = url,
            fingerprint = "fp-$id",
            receivedAtEpochMillis = time
        ),
        enrichment = if (price != null || discount != null) {
            ExtractedProduct(
                dealId = id,
                title = null,
                sellingPriceInr = price,
                advertisedDiscountPercent = discount,
                canonicalUrl = url,
                source = ExtractionSource.TEXT_HEURISTIC,
                confidence = confidence,
                provenance = "test",
                extractedAtEpochMillis = time
            )
        } else {
            null
        },
        evaluation = DealEvaluation(dealId = id, verdict = verdict, score = score),
        isEnriching = false
    )
}
