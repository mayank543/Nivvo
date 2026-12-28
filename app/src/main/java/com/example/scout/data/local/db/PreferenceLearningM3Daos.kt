package com.example.scout.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LlmCacheDao {
    @Query("SELECT * FROM llm_cache WHERE request_hash = :requestHash AND expires_at_epoch_millis > :nowEpochMillis LIMIT 1")
    suspend fun getExact(requestHash: String, nowEpochMillis: Long): LlmCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putExact(entity: LlmCacheEntity)

    @Query("DELETE FROM llm_cache WHERE expires_at_epoch_millis <= :nowEpochMillis")
    suspend fun pruneExpired(nowEpochMillis: Long)

    @Query("DELETE FROM llm_cache")
    suspend fun clearExact()

    @Query("SELECT * FROM llm_tag_cache WHERE normalized_key = :normalizedKey LIMIT 1")
    suspend fun getTags(normalizedKey: String): LlmTagCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTags(entity: LlmTagCacheEntity)

    @Query("DELETE FROM llm_tag_cache")
    suspend fun clearTags()
}

@Dao
interface LlmLabelDao {
    @Query("SELECT * FROM llm_labels ORDER BY created_at_epoch_millis DESC")
    fun observeAll(): Flow<List<LlmLabelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LlmLabelEntity>)

    @Query("DELETE FROM llm_labels")
    suspend fun clearAll()
}

@Dao
interface LlmUsageDao {
    @Query("SELECT * FROM llm_usage_daily WHERE date_key = :dateKey LIMIT 1")
    fun observeForDate(dateKey: String): Flow<LlmUsageDailyEntity?>

    @Query("SELECT * FROM llm_usage_daily ORDER BY date_key DESC")
    fun observeAll(): Flow<List<LlmUsageDailyEntity>>

    @Query("SELECT * FROM llm_usage_daily WHERE date_key = :dateKey LIMIT 1")
    suspend fun getForDate(dateKey: String): LlmUsageDailyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LlmUsageDailyEntity)
}
