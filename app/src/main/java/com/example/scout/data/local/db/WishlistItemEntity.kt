package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.scout.domain.model.BudgetRange
import com.example.scout.domain.model.RequirementStrictness
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority

@Entity(tableName = "wishlist_items")
data class WishlistItemEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val category: String,
    @ColumnInfo(name = "preferred_brands")
    val preferredBrands: List<String>,
    @ColumnInfo(name = "excluded_brands")
    val excludedBrands: List<String>,
    @ColumnInfo(name = "preferred_colors")
    val preferredColors: List<String>,
    val materials: List<String>,
    val sizes: List<String>,
    val attributes: List<String>,
    @ColumnInfo(name = "budget_min_inr")
    val budgetMinInr: Int?,
    @ColumnInfo(name = "budget_max_inr")
    val budgetMaxInr: Int?,
    @ColumnInfo(name = "min_discount_percent")
    val minDiscountPercent: Int?,
    @ColumnInfo(name = "acceptable_substitutions")
    val acceptableSubstitutions: String,
    @ColumnInfo(name = "brand_required")
    val brandRequired: Boolean,
    @ColumnInfo(name = "color_required")
    val colorRequired: Boolean,
    @ColumnInfo(name = "material_required")
    val materialRequired: Boolean,
    @ColumnInfo(name = "size_required")
    val sizeRequired: Boolean,
    @ColumnInfo(name = "budget_required")
    val budgetRequired: Boolean,
    val priority: WishlistPriority,
    @ColumnInfo(name = "priority_sort_order")
    val prioritySortOrder: Int,
    @ColumnInfo(name = "product_url")
    val productUrl: String?,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long
)

fun WishlistItemEntity.toDomain(): WishlistItem = WishlistItem(
    id = id,
    title = title,
    category = category,
    preferredBrands = preferredBrands,
    excludedBrands = excludedBrands,
    preferredColors = preferredColors,
    materials = materials,
    sizes = sizes,
    attributes = attributes,
    budget = BudgetRange(
        minInr = budgetMinInr,
        maxInr = budgetMaxInr
    ),
    minDiscountPercent = minDiscountPercent,
    acceptableSubstitutions = acceptableSubstitutions,
    strictness = RequirementStrictness(
        brandRequired = brandRequired,
        colorRequired = colorRequired,
        materialRequired = materialRequired,
        sizeRequired = sizeRequired,
        budgetRequired = budgetRequired
    ),
    priority = priority,
    productUrl = productUrl,
    isActive = isActive,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis
)

fun WishlistItem.toEntity(): WishlistItemEntity = WishlistItemEntity(
    id = id,
    title = title,
    category = category,
    preferredBrands = preferredBrands,
    excludedBrands = excludedBrands,
    preferredColors = preferredColors,
    materials = materials,
    sizes = sizes,
    attributes = attributes,
    budgetMinInr = budget.minInr,
    budgetMaxInr = budget.maxInr,
    minDiscountPercent = minDiscountPercent,
    acceptableSubstitutions = acceptableSubstitutions,
    brandRequired = strictness.brandRequired,
    colorRequired = strictness.colorRequired,
    materialRequired = strictness.materialRequired,
    sizeRequired = strictness.sizeRequired,
    budgetRequired = strictness.budgetRequired,
    priority = priority,
    prioritySortOrder = priority.sortOrder,
    productUrl = productUrl,
    isActive = isActive,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis
)
