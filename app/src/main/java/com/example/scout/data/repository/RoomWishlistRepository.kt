package com.example.scout.data.repository

import com.example.scout.data.local.db.WishlistDao
import com.example.scout.data.local.db.toDomain
import com.example.scout.data.local.db.toEntity
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.repository.WishlistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomWishlistRepository(
    private val dao: WishlistDao
) : WishlistRepository {

    override fun observeAll(): Flow<List<WishlistItem>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: String): WishlistItem? =
        dao.getById(id)?.toDomain()

    override suspend fun upsert(item: WishlistItem) {
        dao.upsert(item.toEntity())
    }

    override suspend fun delete(id: String) {
        dao.deleteById(id)
    }
}
