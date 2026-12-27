package com.example.scout.ui.wishlist

import com.example.scout.domain.model.RequirementStrictness
import com.example.scout.domain.model.WishlistPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WishlistUiStateTest {

    @Test
    fun toWishlistItem_andBackToDraft_preservesStructuredFields() {
        val draft = WishlistEditorDraft(
            title = "  Black running shorts  ",
            category = "  Activewear ",
            preferredBrandsText = "Nike, Adidas, nike",
            excludedBrandsText = "BrandX",
            preferredColorsText = "Black",
            materialsText = "Polyester",
            sizesText = "M, L",
            attributesText = "lightweight, zipper pocket",
            minBudgetText = "600",
            maxBudgetText = "1800",
            minDiscountText = "25",
            acceptableSubstitutions = "  Decathlon Kalenji  ",
            productUrlText = "   ",
            priority = WishlistPriority.HIGH,
            strictness = RequirementStrictness(brandRequired = true, sizeRequired = true)
        )

        val item = draft.toWishlistItem(nowEpochMillis = 1_000L)
        assertEquals("Black running shorts", item.title)
        assertEquals("Activewear", item.category)
        assertEquals(listOf("Nike", "Adidas"), item.preferredBrands)
        assertEquals(listOf("BrandX"), item.excludedBrands)
        assertEquals(600, item.budget.minInr)
        assertEquals(1800, item.budget.maxInr)
        assertEquals(25, item.minDiscountPercent)
        assertNull(item.productUrl)
        assertEquals(1_000L, item.createdAtEpochMillis)
        assertEquals(1_000L, item.updatedAtEpochMillis)

        val roundTripped = item.toEditorDraft().toWishlistItem(nowEpochMillis = 2_000L)
        assertEquals(item.id, roundTripped.id)
        assertEquals(1_000L, roundTripped.createdAtEpochMillis)
        assertEquals(2_000L, roundTripped.updatedAtEpochMillis)
        assertEquals(item.strictness, roundTripped.strictness)
        assertEquals(item.priority, roundTripped.priority)
    }

    @Test
    fun toWishlistItem_newDraftsGetUniqueIds() {
        val first = WishlistEditorDraft(title = "Item A").toWishlistItem(1L)
        val second = WishlistEditorDraft(title = "Item B").toWishlistItem(1L)
        assertNotEquals(first.id, second.id)
    }
}
