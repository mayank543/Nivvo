package com.example.scout.domain.wishlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WishlistTextParserTest {

    @Test
    fun parse_fullVoiceSentence_extractsStructuredPreferences() {
        val parsed = WishlistTextParser.parse(
            "I want black Nike running shorts size M under 1500 at least 30% off"
        )
        assertEquals(listOf("Nike"), parsed.preferredBrands)
        assertEquals(listOf("Black"), parsed.preferredColors)
        assertEquals(listOf("M"), parsed.sizes)
        assertNull(parsed.minBudgetInr)
        assertEquals(1500, parsed.maxBudgetInr)
        assertEquals(30, parsed.minDiscountPercent)
        assertTrue(parsed.title.contains("running shorts", ignoreCase = true))
    }

    @Test
    fun parse_betweenBudgetAndMaterial() {
        val parsed = WishlistTextParser.parse(
            "Looking for a stainless steel water bottle between 500 and 1200"
        )
        assertEquals(500, parsed.minBudgetInr)
        assertEquals(1200, parsed.maxBudgetInr)
        assertTrue(parsed.materials.contains("Stainless steel"))
        assertTrue(parsed.title.contains("water bottle", ignoreCase = true))
    }

    @Test
    fun parse_simpleTypoPhrase_preservesTitleCleanly() {
        val parsed = WishlistTextParser.parse("sweat pent")
        assertEquals("Sweat pent", parsed.title)
        assertTrue(parsed.preferredBrands.isEmpty())
    }
}
