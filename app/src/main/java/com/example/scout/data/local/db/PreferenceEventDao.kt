package com.example.scout.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.scout.domain.learning.PreferenceEventType
import kotlinx.coroutines.flow.Flow

@Dao
interface PreferenceEventDao {

    @Query(
        """
        SELECT * FROM preference_events
        ORDER BY created_at_epoch_millis DESC
        LIMIT :limit
        """
    )
    fun observeRecent(limit: Int = 500): Flow<List<PreferenceEventEntity>>

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM preference_events
            WHERE fingerprint = :fingerprint AND event_type = :eventType
        )
        """
    )
    suspend fun hasEvent(fingerprint: String, eventType: PreferenceEventType): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: PreferenceEventEntity)

    @Query("DELETE FROM preference_events WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM preference_events")
    suspend fun deleteAll()
}
