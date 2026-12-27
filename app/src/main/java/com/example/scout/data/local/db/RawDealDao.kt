package com.example.scout.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RawDealDao {

    @Query("SELECT * FROM raw_deals ORDER BY received_at_epoch_millis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<RawDealEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(entity: RawDealEntity): Long

    @Query("DELETE FROM raw_deals WHERE id = :id")
    suspend fun deleteById(id: String)
}
