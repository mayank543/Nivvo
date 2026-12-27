package com.example.scout.data.local.db

import com.example.scout.domain.model.BudgetRange
import com.example.scout.domain.model.RequirementStrictness
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority
import org.junit.Assert.assertEquals
import org.junit.Test

class WishlistEntityMapperTest {

    @Test
    fun entityRoundTrip_preservesAllFields() {
        val domain = WishlistItem(
            id = "wish-1",
            title = "Black Running Shorts",
            category = "Activewear",
            preferredBrands = listOf("Nike", "Adidas"),
            excludedBrands = listOf("Generic"),
            preferredColors = listOf("Black"),
            materials = listOf("Polyester"),
            sizes = listOf("M"),
            attributes = listOf("lightweight", "zipper pocket"),
            budget = BudgetRange(minInr = 700, maxInr = 1800),
            minDiscountPercent = 30,
            acceptableSubstitutions = "Decathlon Kalenji",
            strictness = RequirementStrictness(
                brandRequired = true,
                colorRequired = true,
                materialRequired = false,
                sizeRequired = true,
                budgetRequired = false
            ),
            priority = WishlistPriority.HIGH,
            productUrl = "https://www.decathlon.in/p/123",
            isActive = true,
            createdAtEpochMillis = 1000L,
            updatedAtEpochMillis = 2000L
        )

        val entity = domain.toEntity()
        assertEquals(WishlistPriority.HIGH.sortOrder, entity.prioritySortOrder)
        assertEquals(domain, entity.toDomain())
    }

    @Test
    fun roomConverters_unknownPriorityFallsBackToMedium() {
        val converters = RoomConverters()
        assertEquals(WishlistPriority.MEDIUM, converters.decodePriority("UNKNOWN_VALUE"))
        assertEquals("HIGH", converters.encodePriority(WishlistPriority.HIGH))
    }
}
