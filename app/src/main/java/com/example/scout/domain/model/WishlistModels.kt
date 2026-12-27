package com.example.scout.domain.model

enum class WishlistPriority(val sortOrder: Int) {
    HIGH(0),
    MEDIUM(1),
    LOW(2)
}

data class BudgetRange(
    val minInr: Int? = null,
    val maxInr: Int? = null
)

data class RequirementStrictness(
    val brandRequired: Boolean = false,
    val colorRequired: Boolean = false,
    val materialRequired: Boolean = false,
    val sizeRequired: Boolean = false,
    val budgetRequired: Boolean = false
)

/**
 * Pure domain representation of a user's purchasing intention.
 * Kept free of Android/Room annotations so storage can evolve cleanly.
 */
data class WishlistItem(
    val id: String,
    val title: String,
    val category: String = "",
    val preferredBrands: List<String> = emptyList(),
    val excludedBrands: List<String> = emptyList(),
    val preferredColors: List<String> = emptyList(),
    val materials: List<String> = emptyList(),
    val sizes: List<String> = emptyList(),
    val attributes: List<String> = emptyList(),
    val budget: BudgetRange = BudgetRange(),
    val minDiscountPercent: Int? = null,
    val acceptableSubstitutions: String = "",
    val strictness: RequirementStrictness = RequirementStrictness(),
    val priority: WishlistPriority = WishlistPriority.MEDIUM,
    val productUrl: String? = null,
    val isActive: Boolean = true,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long
)
