package com.example.scout.domain.repository

import com.example.scout.domain.model.WishlistItem
import kotlinx.coroutines.flow.Flow

interface WishlistRepository {
    fun observeAll(): Flow<List<WishlistItem>>
    suspend fun getById(id: String): WishlistItem?
    suspend fun upsert(item: WishlistItem)
    suspend fun delete(id: String)
}
