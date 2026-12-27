package com.example.scout.data.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DealEnrichmentDao {

    @Query("SELECT * FROM deal_enrichments")
    fun observeAll(): Flow<List<DealEnrichmentEntity>>

    @Upsert
    suspend fun upsert(entity: DealEnrichmentEntity)
}
