package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource

@Entity(
    tableName = "deal_enrichments",
    foreignKeys = [
        ForeignKey(
            entity = RawDealEntity::class,
            parentColumns = ["id"],
            childColumns = ["deal_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class DealEnrichmentEntity(
    @PrimaryKey
    @ColumnInfo(name = "deal_id")
    val dealId: String,
    val title: String?,
    val brand: String?,
    val category: String?,
    val description: String?,
    @ColumnInfo(name = "selling_price_inr")
    val sellingPriceInr: Double?,
    @ColumnInfo(name = "mrp_inr")
    val mrpInr: Double?,
    @ColumnInfo(name = "advertised_discount_percent")
    val advertisedDiscountPercent: Int?,
    val retailer: String?,
    @ColumnInfo(name = "image_url")
    val imageUrl: String?,
    @ColumnInfo(name = "canonical_url")
    val canonicalUrl: String?,
    val source: ExtractionSource,
    val confidence: ExtractionConfidence,
    val provenance: String,
    @ColumnInfo(name = "extracted_at_epoch_millis")
    val extractedAtEpochMillis: Long
)

fun DealEnrichmentEntity.toDomain(): ExtractedProduct = ExtractedProduct(
    dealId = dealId,
    title = title,
    brand = brand,
    category = category,
    description = description,
    sellingPriceInr = sellingPriceInr,
    mrpInr = mrpInr,
    advertisedDiscountPercent = advertisedDiscountPercent,
    retailer = retailer,
    imageUrl = imageUrl,
    canonicalUrl = canonicalUrl,
    source = source,
    confidence = confidence,
    provenance = provenance,
    extractedAtEpochMillis = extractedAtEpochMillis
)

fun ExtractedProduct.toEntity(): DealEnrichmentEntity = DealEnrichmentEntity(
    dealId = dealId,
    title = title,
    brand = brand,
    category = category,
    description = description,
    sellingPriceInr = sellingPriceInr,
    mrpInr = mrpInr,
    advertisedDiscountPercent = advertisedDiscountPercent,
    retailer = retailer,
    imageUrl = imageUrl,
    canonicalUrl = canonicalUrl,
    source = source,
    confidence = confidence,
    provenance = provenance,
    extractedAtEpochMillis = extractedAtEpochMillis
)
