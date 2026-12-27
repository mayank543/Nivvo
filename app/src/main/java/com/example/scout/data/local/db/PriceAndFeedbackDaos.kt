package com.example.scout.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PriceObservationDao {

    @Query("SELECT * FROM price_observations ORDER BY observed_at_epoch_millis DESC")
    fun observeAll(): Flow<List<PriceObservationEntity>>

    @Query(
        """
        SELECT * FROM price_observations
        WHERE product_key = :productKey
        ORDER BY observed_at_epoch_millis DESC
        LIMIT 1
        """
    )
    suspend fun getLatestForProduct(productKey: String): PriceObservationEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: PriceObservationEntity)
}

@Dao
interface DealFeedbackDao {

    @Query("SELECT * FROM deal_feedback")
    fun observeAll(): Flow<List<DealFeedbackEntity>>

    @Upsert
    suspend fun upsert(entity: DealFeedbackEntity)

    @Query("DELETE FROM deal_feedback WHERE deal_id = :dealId")
    suspend fun deleteByDealId(dealId: String)
}
