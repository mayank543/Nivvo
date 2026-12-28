package com.example.scout.data.repository

import com.example.scout.data.local.db.LlmCacheDao
import com.example.scout.data.local.db.LlmCacheEntity
import com.example.scout.data.local.db.LlmLabelDao
import com.example.scout.data.local.db.LlmLabelEntity
import com.example.scout.data.local.db.LlmTagCacheEntity
import com.example.scout.data.local.db.LlmUsageDao
import com.example.scout.data.local.db.LlmUsageDailyEntity
import com.example.scout.domain.learning.LlmCacheEntry
import com.example.scout.domain.learning.LlmLabel
import com.example.scout.domain.learning.LlmTagCacheEntry
import com.example.scout.domain.learning.LlmUsageDaily
import com.example.scout.domain.repository.LlmCacheRepository
import com.example.scout.domain.repository.LlmLabelRepository
import com.example.scout.domain.repository.LlmUsageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class RoomLlmCacheRepository(
    private val dao: LlmCacheDao
) : LlmCacheRepository {
    override suspend fun getExact(requestHash: String, nowEpochMillis: Long): LlmCacheEntry? =
        dao.getExact(requestHash, nowEpochMillis)?.toDomain()

    override suspend fun putExact(entry: LlmCacheEntry) {
        dao.putExact(LlmCacheEntity.fromDomain(entry))
    }

    override suspend fun pruneExpired(nowEpochMillis: Long) {
        dao.pruneExpired(nowEpochMillis)
    }

    override suspend fun getTags(normalizedKey: String): LlmTagCacheEntry? =
        dao.getTags(normalizedKey)?.toDomain()

    override suspend fun putTags(entry: LlmTagCacheEntry) {
        dao.putTags(LlmTagCacheEntity.fromDomain(entry))
    }

    override suspend fun clearAll() {
        dao.clearExact()
        dao.clearTags()
    }
}

class RoomLlmLabelRepository(
    private val dao: LlmLabelDao
) : LlmLabelRepository {
    override fun observeAll(): Flow<Map<String, LlmLabel>> =
        dao.observeAll().map { rows ->
            rows.associate { it.fingerprint to it.toDomain() }
        }

    override suspend fun upsertAll(labels: List<LlmLabel>) {
        if (labels.isEmpty()) return
        dao.upsertAll(labels.map(LlmLabelEntity::fromDomain))
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }
}

class RoomLlmUsageRepository(
    private val dao: LlmUsageDao
) : LlmUsageRepository {
    override fun observeForDate(dateKey: String): Flow<LlmUsageDaily> =
        dao.observeForDate(dateKey).map { it?.toDomain() ?: LlmUsageDaily(dateKey = dateKey) }

    override fun observeAll(): Flow<List<LlmUsageDaily>> =
        dao.observeAll().map { rows -> rows.map(LlmUsageDailyEntity::toDomain) }

    override suspend fun getForDate(dateKey: String): LlmUsageDaily =
        dao.getForDate(dateKey)?.toDomain() ?: LlmUsageDaily(dateKey = dateKey)

    override suspend fun increment(
        dateKey: String,
        nanoCalls: Int,
        cloudCalls: Int,
        cacheHits: Int,
        failedCalls: Int,
        itemsEvaluated: Int
    ) {
        val current = getForDate(dateKey)
        val updated = current.copy(
            nanoCalls = current.nanoCalls + nanoCalls,
            cloudCalls = current.cloudCalls + cloudCalls,
            cacheHits = current.cacheHits + cacheHits,
            failedCalls = current.failedCalls + failedCalls,
            itemsEvaluated = current.itemsEvaluated + itemsEvaluated
        )
        dao.upsert(LlmUsageDailyEntity.fromDomain(updated))
    }
}

class InMemoryLlmCacheRepository : LlmCacheRepository {
    private val exact = mutableMapOf<String, LlmCacheEntry>()
    private val tags = mutableMapOf<String, LlmTagCacheEntry>()

    override suspend fun getExact(requestHash: String, nowEpochMillis: Long): LlmCacheEntry? =
        exact[requestHash]?.takeIf { it.expiresAtEpochMillis > nowEpochMillis }

    override suspend fun putExact(entry: LlmCacheEntry) {
        exact[entry.requestHash] = entry
    }

    override suspend fun pruneExpired(nowEpochMillis: Long) {
        exact.entries.removeAll { it.value.expiresAtEpochMillis <= nowEpochMillis }
    }

    override suspend fun getTags(normalizedKey: String): LlmTagCacheEntry? = tags[normalizedKey]

    override suspend fun putTags(entry: LlmTagCacheEntry) {
        tags[entry.normalizedKey] = entry
    }

    override suspend fun clearAll() {
        exact.clear()
        tags.clear()
    }
}

class InMemoryLlmLabelRepository : LlmLabelRepository {
    private val state = MutableStateFlow<Map<String, LlmLabel>>(emptyMap())

    override fun observeAll(): Flow<Map<String, LlmLabel>> = state

    override suspend fun upsertAll(labels: List<LlmLabel>) {
        if (labels.isEmpty()) return
        state.update { current ->
            val next = current.toMutableMap()
            labels.forEach { next[it.fingerprint] = it }
            next
        }
    }

    override suspend fun clearAll() {
        state.value = emptyMap()
    }
}

class InMemoryLlmUsageRepository : LlmUsageRepository {
    private val state = MutableStateFlow<Map<String, LlmUsageDaily>>(emptyMap())

    override fun observeForDate(dateKey: String): Flow<LlmUsageDaily> =
        state.map { it[dateKey] ?: LlmUsageDaily(dateKey = dateKey) }

    override fun observeAll(): Flow<List<LlmUsageDaily>> =
        state.map { map -> map.values.sortedByDescending { it.dateKey } }

    override suspend fun getForDate(dateKey: String): LlmUsageDaily =
        state.value[dateKey] ?: LlmUsageDaily(dateKey = dateKey)

    override suspend fun increment(
        dateKey: String,
        nanoCalls: Int,
        cloudCalls: Int,
        cacheHits: Int,
        failedCalls: Int,
        itemsEvaluated: Int
    ) {
        state.update { current ->
            val existing = current[dateKey] ?: LlmUsageDaily(dateKey = dateKey)
            val updated = existing.copy(
                nanoCalls = existing.nanoCalls + nanoCalls,
                cloudCalls = existing.cloudCalls + cloudCalls,
                cacheHits = existing.cacheHits + cacheHits,
                failedCalls = existing.failedCalls + failedCalls,
                itemsEvaluated = existing.itemsEvaluated + itemsEvaluated
            )
            current + (dateKey to updated)
        }
    }
}
