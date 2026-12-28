package com.example.scout.domain.repository

import com.example.scout.domain.learning.LlmCacheEntry
import com.example.scout.domain.learning.LlmLabel
import com.example.scout.domain.learning.LlmTagCacheEntry
import com.example.scout.domain.learning.LlmUsageDaily
import kotlinx.coroutines.flow.Flow

interface LlmCacheRepository {
    suspend fun getExact(requestHash: String, nowEpochMillis: Long): LlmCacheEntry?
    suspend fun putExact(entry: LlmCacheEntry)
    suspend fun pruneExpired(nowEpochMillis: Long)
    suspend fun getTags(normalizedKey: String): LlmTagCacheEntry?
    suspend fun putTags(entry: LlmTagCacheEntry)
    suspend fun clearAll()
}

interface LlmLabelRepository {
    fun observeAll(): Flow<Map<String, LlmLabel>>
    suspend fun upsertAll(labels: List<LlmLabel>)
    suspend fun clearAll()
}

interface LlmUsageRepository {
    fun observeForDate(dateKey: String): Flow<LlmUsageDaily>
    fun observeAll(): Flow<List<LlmUsageDaily>>
    suspend fun getForDate(dateKey: String): LlmUsageDaily
    suspend fun increment(
        dateKey: String,
        nanoCalls: Int = 0,
        cloudCalls: Int = 0,
        cacheHits: Int = 0,
        failedCalls: Int = 0,
        itemsEvaluated: Int = 0
    )
}
