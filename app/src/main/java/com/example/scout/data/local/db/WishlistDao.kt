package com.example.scout.data.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WishlistDao {

    @Query(
        """
        SELECT * FROM wishlist_items
        ORDER BY is_active DESC, priority_sort_order ASC, updated_at_epoch_millis DESC
        """
    )
    fun observeAll(): Flow<List<WishlistItemEntity>>

    @Query("SELECT * FROM wishlist_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WishlistItemEntity?

    @Upsert
    suspend fun upsert(item: WishlistItemEntity)

    @Query("DELETE FROM wishlist_items WHERE id = :id")
    suspend fun deleteById(id: String)
}
