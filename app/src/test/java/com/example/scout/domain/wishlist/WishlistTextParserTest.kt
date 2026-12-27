package com.example.scout.domain.wishlist

import com.example.scout.domain.model.WishlistPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WishlistTextParserTest {

    @Test
    fun parse_spokenMaxPricePhraseOnly_fillsMaxBudgetWithoutBlankTitle() {
        val parsed = WishlistTextParser.parse(
            "the maximum price should be two thousand rupees"
        )
        assertEquals(2000, parsed.maxBudgetInr)
        assertNull(parsed.minBudgetInr)
        assertNull(parsed.title)
        assertTrue(parsed.filledFieldLabels.contains("Max ₹"))
    }

    @Test
    fun parse_fullNaturalSpokenSentence_fillsEntireForm() {
        val parsed = WishlistTextParser.parse(
            "High priority black Nike or Adidas sweat pent, exclude Puma, size medium, lightweight, " +
                "maximum price should be two thousand rupees, at least thirty percent off, " +
                "must be Nike, open to Decathlon Kalenji"
        )
        assertEquals(WishlistPriority.HIGH, parsed.priority)
        assertEquals(listOf("Nike", "Adidas"), parsed.preferredBrands)
        assertEquals(listOf("Puma"), parsed.excludedBrands)
        assertEquals(listOf("Black"), parsed.preferredColors)
        assertEquals(listOf("M"), parsed.sizes)
        assertTrue(parsed.attributes.contains("lightweight"))
        assertEquals(2000, parsed.maxBudgetInr)
        assertEquals(30, parsed.minDiscountPercent)
        assertTrue(parsed.strictness.brandRequired)
        assertEquals("Decathlon Kalenji", parsed.acceptableSubstitutions)
        assertEquals("Apparel", parsed.category)
        assertTrue(parsed.title?.contains("sweat pent", ignoreCase = true) == true)
    }

    @Test
    fun parse_betweenBudgetWithWordsAndMaterialAndCapacity() {
        val parsed = WishlistTextParser.parse(
            "Looking for a stainless steel water bottle 500 to 750 ml between five hundred and fifteen hundred"
        )
        assertEquals(500, parsed.minBudgetInr)
        assertEquals(1500, parsed.maxBudgetInr)
        assertEquals(listOf("Stainless steel"), parsed.materials)
        assertTrue(parsed.attributes.any { it.contains("500 to 750 ml", ignoreCase = true) })
        assertEquals("Everyday", parsed.category)
        assertTrue(parsed.title?.contains("water bottle", ignoreCase = true) == true)
    }

    @Test
    fun parse_shorthandKAndUrlAndStrictBudget() {
        val parsed = WishlistTextParser.parse(
            "Running shoes strictly under 2.5k https://www.decathlon.in/p/shoes-99"
        )
        assertEquals(2500, parsed.maxBudgetInr)
        assertTrue(parsed.strictness.budgetRequired)
        assertEquals("https://www.decathlon.in/p/shoes-99", parsed.productUrl)
        assertEquals("Activewear", parsed.category)
    }

    @Test
    fun normalizeSpokenText_handlesNumbersPercentAndCommas() {
        assertEquals(
            "max price 2500 discount 30%",
            WishlistTextParser.normalizeSpokenText("max price two thousand five hundred discount thirty percent")
        )
        assertEquals("budget 1500", WishlistTextParser.normalizeSpokenText("budget 1.5k"))
        assertEquals("budget 2000", WishlistTextParser.normalizeSpokenText("budget 2,000"))
    }
}
