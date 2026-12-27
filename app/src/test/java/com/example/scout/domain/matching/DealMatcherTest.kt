package com.example.scout.domain.matching

import com.example.scout.domain.model.BudgetRange
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.RequirementStrictness
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DealMatcherTest {

    private val runningShorts = WishlistItem(
        id = "w-shorts",
        title = "Black Running Shorts",
        category = "Activewear",
        preferredBrands = listOf("Nike", "Adidas"),
        excludedBrands = listOf("GenericBrand"),
        preferredColors = listOf("Black"),
        sizes = listOf("M"),
        budget = BudgetRange(maxInr = 1800),
        minDiscountPercent = 30,
        strictness = RequirementStrictness(brandRequired = true),
        priority = WishlistPriority.HIGH,
        createdAtEpochMillis = 0L,
        updatedAtEpochMillis = 0L
    )

    @Test
    fun evaluate_unrelatedLargeDiscount_isNotRelevant() {
        val deal = rawDeal("Bluetooth Speaker 85% off ₹499")
        val enriched = enriched("d1", "Bluetooth Speaker", brand = "JBL", price = 499.0, mrp = 3299.0, discount = 85)
        val result = DealMatcher.evaluate(deal, enriched, listOf(runningShorts))
        assertEquals(OpportunityVerdict.NOT_RELEVANT, result.verdict)
    }

    @Test
    fun evaluate_pausedWishlistItem_isIgnored() {
        val paused = runningShorts.copy(isActive = false)
        val deal = rawDeal("Nike Black Running Shorts ₹899")
        val enriched = enriched("d1", "Nike Black Running Shorts", brand = "Nike", price = 899.0, mrp = 1795.0, discount = 50)
        assertEquals(OpportunityVerdict.NOT_RELEVANT, DealMatcher.evaluate(deal, enriched, listOf(paused)).verdict)
    }

    @Test
    fun evaluate_excludedBrand_rejectsMatch() {
        val deal = rawDeal("GenericBrand Black Running Shorts ₹499")
        val enriched = enriched("d1", "GenericBrand Black Running Shorts", brand = "GenericBrand", price = 499.0, mrp = 1500.0, discount = 67)
        val result = DealMatcher.evaluate(deal, enriched, listOf(runningShorts))
        assertEquals(OpportunityVerdict.NOT_RELEVANT, result.verdict)
        assertTrue(result.explanation.contains("Excluded brand"))
    }

    @Test
    fun evaluate_exactMatchMeetingBrandBudgetAndDiscount_isBuyNow() {
        val deal = rawDeal("Nike Dri-FIT Black Running Shorts")
        val enriched = enriched("d1", "Nike Dri-FIT Black Running Shorts", brand = "Nike", price = 899.0, mrp = 1795.0, discount = 50)
        val result = DealMatcher.evaluate(deal, enriched, listOf(runningShorts))
        assertEquals(OpportunityVerdict.BUY_NOW, result.verdict)
        assertEquals("w-shorts", result.matchedWishlistItemId)
        assertTrue(result.explanation.contains("Nike"))
        assertTrue(result.explanation.contains("50% off"))
    }

    @Test
    fun evaluate_missingRequiredBrand_isNotRelevant() {
        val deal = rawDeal("Puma Black Running Shorts ₹899")
        val enriched = enriched("d1", "Puma Black Running Shorts", brand = "Puma", price = 899.0, mrp = 1799.0, discount = 50)
        val result = DealMatcher.evaluate(deal, enriched, listOf(runningShorts))
        assertEquals(OpportunityVerdict.NOT_RELEVANT, result.verdict)
        assertTrue(result.explanation.contains("Required brand"))
    }

    @Test
    fun evaluate_unverifiedPrice_staysKeepWatching() {
        val deal = rawDeal("Nike Black Running Shorts on sale")
        val result = DealMatcher.evaluate(deal, enrichment = null, listOf(runningShorts))
        assertEquals(OpportunityVerdict.KEEP_WATCHING, result.verdict)
        assertTrue(result.explanation.contains("Price not verified"))
    }

    @Test
    fun evaluate_belowMinDiscountTarget_isKeepWatching() {
        val deal = rawDeal("Adidas Black Running Shorts ₹1499")
        val enriched = enriched("d1", "Adidas Black Running Shorts", brand = "Adidas", price = 1499.0, mrp = 1799.0, discount = 17)
        val result = DealMatcher.evaluate(deal, enriched, listOf(runningShorts))
        assertEquals(OpportunityVerdict.KEEP_WATCHING, result.verdict)
        assertTrue(result.explanation.contains("target 30%+"))
    }

    @Test
    fun evaluate_budgetOverMax_flexibleKeepsWatching_strictRejects() {
        val deal = rawDeal("Nike Black Running Shorts ₹2200")
        val enriched = enriched("d1", "Nike Black Running Shorts", brand = "Nike", price = 2200.0, mrp = 3500.0, discount = 37)

        val flexibleResult = DealMatcher.evaluate(deal, enriched, listOf(runningShorts))
        assertEquals(OpportunityVerdict.KEEP_WATCHING, flexibleResult.verdict)

        val strictBudgetItem = runningShorts.copy(
            strictness = runningShorts.strictness.copy(budgetRequired = true)
        )
        val strictResult = DealMatcher.evaluate(deal, enriched, listOf(strictBudgetItem))
        assertEquals(OpportunityVerdict.NOT_RELEVANT, strictResult.verdict)
    }

    @Test
    fun evaluate_exactUrlMatchWithinBudget_isBuyNow() {
        val itemWithUrl = runningShorts.copy(
            productUrl = "https://www.decathlon.in/p/shorts-123?utm_source=app",
            minDiscountPercent = null,
            strictness = RequirementStrictness()
        )
        val deal = rawDeal(
            text = "Price update https://www.decathlon.in/p/shorts-123?ref=abc",
            url = "https://www.decathlon.in/p/shorts-123"
        )
        val enriched = enriched("d1", "Run 100 Shorts", brand = "Decathlon", price = 599.0, mrp = 999.0, discount = 40, url = "https://www.decathlon.in/p/shorts-123")
        val result = DealMatcher.evaluate(deal, enriched, listOf(itemWithUrl))
        assertEquals(OpportunityVerdict.BUY_NOW, result.verdict)
        assertTrue(result.explanation.contains("Exact link match"))
    }

    @Test
    fun evaluate_requiredSize_usesWordBoundaryNotSubstring() {
        val sizeStrict = runningShorts.copy(
            strictness = RequirementStrictness(brandRequired = true, sizeRequired = true)
        )
        // Contains "Men" (has letter 'm') but NOT standalone size M.
        val deal = rawDeal("Nike Men Black Running Shorts ₹899")
        val enriched = enriched("d1", "Nike Men Black Running Shorts", brand = "Nike", price = 899.0, mrp = 1799.0, discount = 50)
        assertEquals(OpportunityVerdict.NOT_RELEVANT, DealMatcher.evaluate(deal, enriched, listOf(sizeStrict)).verdict)
    }

    private fun rawDeal(text: String, url: String? = null) = RawDealInput(
        id = "d1",
        source = DealSource.NOTIFICATION,
        rawText = text,
        extractedUrl = url,
        normalizedUrl = url,
        fingerprint = "fp-1",
        receivedAtEpochMillis = 100L
    )

    private fun enriched(
        dealId: String,
        title: String,
        brand: String?,
        price: Double?,
        mrp: Double?,
        discount: Int?,
        url: String? = null
    ) = ExtractedProduct(
        dealId = dealId,
        title = title,
        brand = brand,
        sellingPriceInr = price,
        mrpInr = mrp,
        advertisedDiscountPercent = discount,
        canonicalUrl = url,
        source = ExtractionSource.JSON_LD,
        confidence = ExtractionConfidence.HIGH,
        provenance = "Test fixture",
        extractedAtEpochMillis = 200L
    )
}
