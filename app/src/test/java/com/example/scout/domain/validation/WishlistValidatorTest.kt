package com.example.scout.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WishlistValidatorTest {

    @Test
    fun parseTerms_trimsAndDeduplicatesCaseInsensitively() {
        val parsed = WishlistValidator.parseTerms(" Nike, adidas ,NIKE, , Puma ,Adidas ")
        assertEquals(listOf("Nike", "adidas", "Puma"), parsed)
    }

    @Test
    fun validate_minimalValidItem_hasNoErrors() {
        val errors = WishlistValidator.validate(
            title = "Black running shorts",
            preferredBrands = emptyList(),
            excludedBrands = emptyList(),
            minBudgetText = "",
            maxBudgetText = "",
            minDiscountText = "",
            productUrlText = ""
        )
        assertFalse(errors.hasErrors)
    }

    @Test
    fun validate_blankTitle_returnsTitleError() {
        val errors = WishlistValidator.validate(
            title = "   ",
            preferredBrands = emptyList(),
            excludedBrands = emptyList(),
            minBudgetText = "",
            maxBudgetText = "",
            minDiscountText = "",
            productUrlText = ""
        )
        assertNotNull(errors.titleError)
        assertTrue(errors.hasErrors)
    }

    @Test
    fun validate_overlappingPreferredAndExcludedBrands_returnsBrandsError() {
        val errors = WishlistValidator.validate(
            title = "Jacket",
            preferredBrands = listOf("Nike", "Adidas"),
            excludedBrands = listOf("adidas", "Puma"),
            minBudgetText = "",
            maxBudgetText = "",
            minDiscountText = "",
            productUrlText = ""
        )
        assertNotNull(errors.brandsError)
    }

    @Test
    fun validate_invertedBudget_returnsBudgetError() {
        val errors = WishlistValidator.validate(
            title = "Water bottle",
            preferredBrands = emptyList(),
            excludedBrands = emptyList(),
            minBudgetText = "1500",
            maxBudgetText = "800",
            minDiscountText = "",
            productUrlText = ""
        )
        assertNotNull(errors.budgetError)
    }

    @Test
    fun validate_negativeOrNonNumericBudget_returnsBudgetError() {
        val negative = WishlistValidator.validate(
            title = "Water bottle",
            preferredBrands = emptyList(),
            excludedBrands = emptyList(),
            minBudgetText = "-100",
            maxBudgetText = "",
            minDiscountText = "",
            productUrlText = ""
        )
        val nonNumeric = WishlistValidator.validate(
            title = "Water bottle",
            preferredBrands = emptyList(),
            excludedBrands = emptyList(),
            minBudgetText = "",
            maxBudgetText = "abc",
            minDiscountText = "",
            productUrlText = ""
        )
        assertNotNull(negative.budgetError)
        assertNotNull(nonNumeric.budgetError)
    }

    @Test
    fun validate_discountBounds_allows1To95Only() {
        val tooLow = WishlistValidator.validate("Shoes", emptyList(), emptyList(), "", "", "0", "")
        val tooHigh = WishlistValidator.validate("Shoes", emptyList(), emptyList(), "", "", "96", "")
        val valid = WishlistValidator.validate("Shoes", emptyList(), emptyList(), "", "", "35", "")
        assertNotNull(tooLow.discountError)
        assertNotNull(tooHigh.discountError)
        assertNull(valid.discountError)
    }

    @Test
    fun validate_productUrl_requiresHttpOrHttpsWithHost() {
        val invalidScheme = WishlistValidator.validate(
            "Shorts", emptyList(), emptyList(), "", "", "", "ftp://example.com/item"
        )
        val noScheme = WishlistValidator.validate(
            "Shorts", emptyList(), emptyList(), "", "", "", "www.flipkart.com/item"
        )
        val validHttps = WishlistValidator.validate(
            "Shorts", emptyList(), emptyList(), "", "", "", "https://www.decathlon.in/p/123"
        )
        assertNotNull(invalidScheme.urlError)
        assertNotNull(noScheme.urlError)
        assertNull(validHttps.urlError)
    }
}
