package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.scout.domain.learning.LlmCacheEntry
import com.example.scout.domain.learning.LlmLabel
import com.example.scout.domain.learning.LlmProvider
import com.example.scout.domain.learning.LlmTagCacheEntry
import com.example.scout.domain.learning.LlmUsageDaily

@Entity(
    tableName = "llm_cache",
    indices = [Index(value = ["expires_at_epoch_millis"])]
)
data class LlmCacheEntity(
    @PrimaryKey
    @ColumnInfo(name = "request_hash")
    val requestHash: String,
    @ColumnInfo(name = "response_json")
    val responseJson: String,
    @ColumnInfo(name = "provider")
    val provider: LlmProvider,
    @ColumnInfo(name = "model_name")
    val modelName: String,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "expires_at_epoch_millis")
    val expiresAtEpochMillis: Long
) {
    fun toDomain(): LlmCacheEntry = LlmCacheEntry(
        requestHash = requestHash,
        responseJson = responseJson,
        provider = provider,
        modelName = modelName,
        createdAtEpochMillis = createdAtEpochMillis,
        expiresAtEpochMillis = expiresAtEpochMillis
    )

    companion object {
        fun fromDomain(entry: LlmCacheEntry): LlmCacheEntity = LlmCacheEntity(
            requestHash = entry.requestHash,
            responseJson = entry.responseJson,
            provider = entry.provider,
            modelName = entry.modelName,
            createdAtEpochMillis = entry.createdAtEpochMillis,
            expiresAtEpochMillis = entry.expiresAtEpochMillis
        )
    }
}

@Entity(tableName = "llm_tag_cache")
data class LlmTagCacheEntity(
    @PrimaryKey
    @ColumnInfo(name = "normalized_key")
    val normalizedKey: String,
    @ColumnInfo(name = "brand")
    val brand: String?,
    @ColumnInfo(name = "category")
    val category: String?,
    @ColumnInfo(name = "gender")
    val gender: String?,
    @ColumnInfo(name = "style_tags")
    val styleTags: List<String>,
    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long
) {
    fun toDomain(): LlmTagCacheEntry = LlmTagCacheEntry(
        normalizedKey = normalizedKey,
        brand = brand,
        category = category,
        gender = gender,
        styleTags = styleTags,
        updatedAtEpochMillis = updatedAtEpochMillis
    )

    companion object {
        fun fromDomain(entry: LlmTagCacheEntry): LlmTagCacheEntity = LlmTagCacheEntity(
            normalizedKey = entry.normalizedKey,
            brand = entry.brand,
            category = entry.category,
            gender = entry.gender,
            styleTags = entry.styleTags,
            updatedAtEpochMillis = entry.updatedAtEpochMillis
        )
    }
}

@Entity(tableName = "llm_labels")
data class LlmLabelEntity(
    @PrimaryKey
    @ColumnInfo(name = "fingerprint")
    val fingerprint: String,
    @ColumnInfo(name = "score")
    val score: Double,
    @ColumnInfo(name = "confidence")
    val confidence: Double,
    @ColumnInfo(name = "reason")
    val reason: String,
    @ColumnInfo(name = "provider")
    val provider: LlmProvider,
    @ColumnInfo(name = "model_name")
    val modelName: String,
    @ColumnInfo(name = "brand")
    val brand: String?,
    @ColumnInfo(name = "category")
    val category: String?,
    @ColumnInfo(name = "gender")
    val gender: String?,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long
) {
    fun toDomain(): LlmLabel = LlmLabel(
        fingerprint = fingerprint,
        score = score,
        confidence = confidence,
        reason = reason,
        provider = provider,
        modelName = modelName,
        brand = brand,
        category = category,
        gender = gender,
        createdAtEpochMillis = createdAtEpochMillis
    )

    companion object {
        fun fromDomain(label: LlmLabel): LlmLabelEntity = LlmLabelEntity(
            fingerprint = label.fingerprint,
            score = label.score,
            confidence = label.confidence,
            reason = label.reason,
            provider = label.provider,
            modelName = label.modelName,
            brand = label.brand,
            category = label.category,
            gender = label.gender,
            createdAtEpochMillis = label.createdAtEpochMillis
        )
    }
}

@Entity(tableName = "llm_usage_daily")
data class LlmUsageDailyEntity(
    @PrimaryKey
    @ColumnInfo(name = "date_key")
    val dateKey: String,
    @ColumnInfo(name = "nano_calls")
    val nanoCalls: Int,
    @ColumnInfo(name = "cloud_calls")
    val cloudCalls: Int,
    @ColumnInfo(name = "cache_hits")
    val cacheHits: Int,
    @ColumnInfo(name = "failed_calls")
    val failedCalls: Int,
    @ColumnInfo(name = "items_evaluated")
    val itemsEvaluated: Int
) {
    fun toDomain(): LlmUsageDaily = LlmUsageDaily(
        dateKey = dateKey,
        nanoCalls = nanoCalls,
        cloudCalls = cloudCalls,
        cacheHits = cacheHits,
        failedCalls = failedCalls,
        itemsEvaluated = itemsEvaluated
    )

    companion object {
        fun fromDomain(usage: LlmUsageDaily): LlmUsageDailyEntity = LlmUsageDailyEntity(
            dateKey = usage.dateKey,
            nanoCalls = usage.nanoCalls,
            cloudCalls = usage.cloudCalls,
            cacheHits = usage.cacheHits,
            failedCalls = usage.failedCalls,
            itemsEvaluated = usage.itemsEvaluated
        )
    }
}
