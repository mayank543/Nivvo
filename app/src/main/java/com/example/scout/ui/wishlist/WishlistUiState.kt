package com.example.scout.ui.wishlist

import com.example.scout.domain.model.BudgetRange
import com.example.scout.domain.model.RequirementStrictness
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority
import com.example.scout.domain.validation.WishlistValidationErrors
import com.example.scout.domain.validation.WishlistValidator
import java.util.UUID

data class WishlistEditorDraft(
    val editingItemId: String? = null,
    val createdAtEpochMillis: Long? = null,
    val title: String = "",
    val category: String = "",
    val preferredBrandsText: String = "",
    val excludedBrandsText: String = "",
    val preferredColorsText: String = "",
    val materialsText: String = "",
    val sizesText: String = "",
    val attributesText: String = "",
    val minBudgetText: String = "",
    val maxBudgetText: String = "",
    val minDiscountText: String = "",
    val acceptableSubstitutions: String = "",
    val productUrlText: String = "",
    val priority: WishlistPriority = WishlistPriority.MEDIUM,
    val strictness: RequirementStrictness = RequirementStrictness(),
    val isActive: Boolean = true,
    val errors: WishlistValidationErrors = WishlistValidationErrors()
) {
    val isEditing: Boolean get() = editingItemId != null

    fun toWishlistItem(nowEpochMillis: Long): WishlistItem {
        val preferredBrands = WishlistValidator.parseTerms(preferredBrandsText)
        val excludedBrands = WishlistValidator.parseTerms(excludedBrandsText)
        return WishlistItem(
            id = editingItemId ?: UUID.randomUUID().toString(),
            title = title.trim(),
            category = category.trim(),
            preferredBrands = preferredBrands,
            excludedBrands = excludedBrands,
            preferredColors = WishlistValidator.parseTerms(preferredColorsText),
            materials = WishlistValidator.parseTerms(materialsText),
            sizes = WishlistValidator.parseTerms(sizesText),
            attributes = WishlistValidator.parseTerms(attributesText),
            budget = BudgetRange(
                minInr = WishlistValidator.parseOptionalNonNegativeInt(minBudgetText),
                maxInr = WishlistValidator.parseOptionalNonNegativeInt(maxBudgetText)
            ),
            minDiscountPercent = WishlistValidator.parseOptionalNonNegativeInt(minDiscountText),
            acceptableSubstitutions = acceptableSubstitutions.trim(),
            strictness = strictness,
            priority = priority,
            productUrl = productUrlText.trim().takeIf { it.isNotEmpty() },
            isActive = isActive,
            createdAtEpochMillis = createdAtEpochMillis ?: nowEpochMillis,
            updatedAtEpochMillis = nowEpochMillis
        )
    }
}

fun WishlistItem.toEditorDraft(): WishlistEditorDraft = WishlistEditorDraft(
    editingItemId = id,
    createdAtEpochMillis = createdAtEpochMillis,
    title = title,
    category = category,
    preferredBrandsText = preferredBrands.joinToString(", "),
    excludedBrandsText = excludedBrands.joinToString(", "),
    preferredColorsText = preferredColors.joinToString(", "),
    materialsText = materials.joinToString(", "),
    sizesText = sizes.joinToString(", "),
    attributesText = attributes.joinToString(", "),
    minBudgetText = budget.minInr?.toString().orEmpty(),
    maxBudgetText = budget.maxInr?.toString().orEmpty(),
    minDiscountText = minDiscountPercent?.toString().orEmpty(),
    acceptableSubstitutions = acceptableSubstitutions,
    productUrlText = productUrl.orEmpty(),
    priority = priority,
    strictness = strictness,
    isActive = isActive
)

data class WishlistUiState(
    val items: List<WishlistItem> = emptyList(),
    val editorDraft: WishlistEditorDraft? = null,
    val pendingDeleteItem: WishlistItem? = null
)
