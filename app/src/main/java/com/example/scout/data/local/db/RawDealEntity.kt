package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput

@Entity(
    tableName = "raw_deals",
    indices = [
        Index(value = ["fingerprint"], unique = true)
    ]
)
data class RawDealEntity(
    @PrimaryKey
    val id: String,
    val source: DealSource,
    @ColumnInfo(name = "source_package")
    val sourcePackage: String?,
    @ColumnInfo(name = "raw_title")
    val rawTitle: String?,
    @ColumnInfo(name = "raw_text")
    val rawText: String,
    @ColumnInfo(name = "extracted_url")
    val extractedUrl: String?,
    @ColumnInfo(name = "normalized_url")
    val normalizedUrl: String?,
    val fingerprint: String,
    @ColumnInfo(name = "received_at_epoch_millis")
    val receivedAtEpochMillis: Long
)

fun RawDealEntity.toDomain(): RawDealInput = RawDealInput(
    id = id,
    source = source,
    sourcePackage = sourcePackage,
    rawTitle = rawTitle,
    rawText = rawText,
    extractedUrl = extractedUrl,
    normalizedUrl = normalizedUrl,
    fingerprint = fingerprint,
    receivedAtEpochMillis = receivedAtEpochMillis
)

fun RawDealInput.toEntity(): RawDealEntity = RawDealEntity(
    id = id,
    source = source,
    sourcePackage = sourcePackage,
    rawTitle = rawTitle,
    rawText = rawText,
    extractedUrl = extractedUrl,
    normalizedUrl = normalizedUrl,
    fingerprint = fingerprint,
    receivedAtEpochMillis = receivedAtEpochMillis
)
