package com.example.scout.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.scout.domain.learning.ModelKind
import kotlinx.coroutines.flow.Flow

@Dao
interface SharedItemDao {
    @Query("SELECT * FROM shared_items ORDER BY created_at_epoch_millis DESC")
    fun observeAll(): Flow<List<SharedItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SharedItemEntity)

    @Query("SELECT * FROM shared_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SharedItemEntity?

    @Query("DELETE FROM shared_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ItemEmbeddingDao {
    @Query("SELECT * FROM item_embeddings WHERE model_signature = :modelSignature")
    fun observeBySignature(modelSignature: String): Flow<List<ItemEmbeddingEntity>>

    @Query("SELECT * FROM item_embeddings WHERE fingerprint = :fingerprint AND model_signature = :modelSignature LIMIT 1")
    suspend fun get(fingerprint: String, modelSignature: String): ItemEmbeddingEntity?

    @Upsert
    suspend fun upsert(entity: ItemEmbeddingEntity)

    @Query("DELETE FROM item_embeddings WHERE model_signature != :activeSignature")
    suspend fun deleteStaleSignatures(activeSignature: String)
}

@Dao
interface PreferenceModelStateDao {
    @Query("SELECT * FROM preference_model_state WHERE kind = :kind AND is_active = 1 ORDER BY created_at_epoch_millis DESC LIMIT 1")
    fun observeActive(kind: ModelKind): Flow<PreferenceModelStateEntity?>

    @Query("SELECT * FROM preference_model_state WHERE kind = :kind AND is_active = 1 ORDER BY created_at_epoch_millis DESC LIMIT 1")
    suspend fun getActive(kind: ModelKind): PreferenceModelStateEntity?

    @Query("UPDATE preference_model_state SET is_active = 0 WHERE kind = :kind")
    suspend fun deactivateAll(kind: ModelKind)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PreferenceModelStateEntity)

    @Transaction
    suspend fun promote(entity: PreferenceModelStateEntity) {
        deactivateAll(entity.kind)
        insert(entity.copy(isActive = true))
    }

    @Query("DELETE FROM preference_model_state")
    suspend fun deleteAll()
}
