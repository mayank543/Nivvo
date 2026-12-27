package com.example.scout.domain.matching

import com.example.scout.domain.model.BudgetRange
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordSynonymsAndMatchingTest {

    @Test
    fun sweatPentTypo_matchesJoggersTrackPantsAndTrousers() {
        val wishlist = listOf(wish("w1", "Black sweat pent", maxInr = 2000))

        val joggers = DealMatcher.evaluate(
            deal("d1", "Nike Black Joggers"),
            enriched("d1", "Nike Black Joggers", brand = "Nike", price = 1299.0, mrp = 2499.0, discount = 48),
            wishlist
        )
        assertTrue(joggers.verdict.isRelevant)
        assertTrue(joggers.explanation.contains("similar", ignoreCase = true))

        val trackPants = DealMatcher.evaluate(
            deal("d2", "Adidas Track Pants"),
            enriched("d2", "Adidas Track Pants", brand = "Adidas", price = 1199.0, mrp = 2299.0, discount = 48),
            wishlist
        )
        assertTrue(trackPants.verdict.isRelevant)

        val trousers = DealMatcher.evaluate(
            deal("d3", "Cotton Black Trousers"),
            enriched("d3", "Cotton Black Trousers", brand = "Decathlon", price = 999.0, mrp = 1599.0, discount = 38),
            wishlist
        )
        assertEquals(OpportunityVerdict.WORTH_CONSIDERING, trousers.verdict)
        assertTrue(trousers.explanation.contains("style", ignoreCase = true))
    }

    @Test
    fun tShirt_matchesTeeTshirtAndRelatedPolo() {
        val wishlist = listOf(wish("w1", "Black T shirt", maxInr = 1500))

        val tee = DealMatcher.evaluate(
            deal("d1", "Nike Black Tee"),
            enriched("d1", "Nike Black Tee", brand = "Nike", price = 799.0, mrp = 1499.0, discount = 47),
            wishlist
        )
        assertTrue(tee.verdict.isRelevant)

        val polo = DealMatcher.evaluate(
            deal("d2", "Adidas Black Polo"),
            enriched("d2", "Adidas Black Polo", brand = "Adidas", price = 999.0, mrp = 1999.0, discount = 50),
            wishlist
        )
        // Related style stays Worth considering (doesn't auto-escalate to Buy now without exact/synonym match).
        assertEquals(OpportunityVerdict.WORTH_CONSIDERING, polo.verdict)
        assertTrue(polo.explanation.contains("style", ignoreCase = true))
    }

    @Test
    fun blackTshirt_doesNotFalselyMatchBlackSocksOrShorts() {
        val wishlist = listOf(wish("w1", "Black T-shirt", maxInr = 1500))

        val socks = DealMatcher.evaluate(
            deal("d1", "Nike Black Socks 3 pack"),
            enriched("d1", "Nike Black Socks 3 pack", brand = "Nike", price = 399.0, mrp = 699.0, discount = 43),
            wishlist
        )
        assertEquals(OpportunityVerdict.NOT_RELEVANT, socks.verdict)

        val shorts = DealMatcher.evaluate(
            deal("d2", "Black Running Shorts"),
            enriched("d2", "Black Running Shorts", brand = "Nike", price = 899.0, mrp = 1799.0, discount = 50),
            wishlist
        )
        assertEquals(OpportunityVerdict.NOT_RELEVANT, shorts.verdict)
    }

    @Test
    fun exactMatchScoresHigherThanSynonymAndRelated() {
        val wishlist = listOf(wish("w1", "Black Sweatpants", maxInr = 2000))
        val exact = DealMatcher.evaluate(
            deal("d1", "Black Sweatpants"),
            enriched("d1", "Black Sweatpants", brand = null, price = 999.0, mrp = 1999.0, discount = 50),
            wishlist
        )
        val synonym = DealMatcher.evaluate(
            deal("d2", "Black Joggers"),
            enriched("d2", "Black Joggers", brand = null, price = 999.0, mrp = 1999.0, discount = 50),
            wishlist
        )
        val related = DealMatcher.evaluate(
            deal("d3", "Black Trousers"),
            enriched("d3", "Black Trousers", brand = null, price = 999.0, mrp = 1999.0, discount = 50),
            wishlist
        )
        assertTrue(exact.score > synonym.score)
        assertTrue(synonym.score > related.score)
    }

    @Test
    fun editDistance_isStrictlyBounded() {
        assertTrue(KeywordSynonyms.isWithinEditDistance("sweatpent", "sweatpant", 1))
        assertTrue(KeywordSynonyms.isWithinEditDistance("pent", "pant", 1))
        assertFalse(KeywordSynonyms.isWithinEditDistance("shirt", "shorts", 1))
    }

    private fun wish(id: String, title: String, maxInr: Int?) = WishlistItem(
        id = id,
        title = title,
        budget = BudgetRange(maxInr = maxInr),
        priority = WishlistPriority.MEDIUM,
        createdAtEpochMillis = 0L,
        updatedAtEpochMillis = 0L
    )

    private fun deal(id: String, text: String) = RawDealInput(
        id = id,
        source = DealSource.NOTIFICATION,
        rawText = text,
        fingerprint = "fp-$id",
        receivedAtEpochMillis = 100L
    )

    private fun enriched(
        id: String,
        title: String,
        brand: String?,
        price: Double,
        mrp: Double,
        discount: Int
    ) = ExtractedProduct(
        dealId = id,
        title = title,
        brand = brand,
        sellingPriceInr = price,
        mrpInr = mrp,
        advertisedDiscountPercent = discount,
        source = ExtractionSource.JSON_LD,
        confidence = ExtractionConfidence.HIGH,
        provenance = "test",
        extractedAtEpochMillis = 200L
    )
}
