package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.PriceObservation

@Entity(
    tableName = "price_observations",
    indices = [
        Index(value = ["product_key"])
    ]
)
data class PriceObservationEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "product_key")
    val productKey: String,
    @ColumnInfo(name = "deal_id")
    val dealId: String?,
    val title: String,
    val retailer: String?,
    @ColumnInfo(name = "canonical_url")
    val canonicalUrl: String?,
    @ColumnInfo(name = "selling_price_inr")
    val sellingPriceInr: Double,
    @ColumnInfo(name = "mrp_inr")
    val mrpInr: Double?,
    val source: ExtractionSource,
    @ColumnInfo(name = "observed_at_epoch_millis")
    val observedAtEpochMillis: Long
)

fun PriceObservationEntity.toDomain(): PriceObservation = PriceObservation(
    id = id,
    productKey = productKey,
    dealId = dealId,
    title = title,
    retailer = retailer,
    canonicalUrl = canonicalUrl,
    sellingPriceInr = sellingPriceInr,
    mrpInr = mrpInr,
    source = source,
    observedAtEpochMillis = observedAtEpochMillis
)

fun PriceObservation.toEntity(): PriceObservationEntity = PriceObservationEntity(
    id = id,
    productKey = productKey,
    dealId = dealId,
    title = title,
    retailer = retailer,
    canonicalUrl = canonicalUrl,
    sellingPriceInr = sellingPriceInr,
    mrpInr = mrpInr,
    source = source,
    observedAtEpochMillis = observedAtEpochMillis
)
