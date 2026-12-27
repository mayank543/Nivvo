package com.example.scout.data.repository

import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.repository.WishlistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Temporary in-memory repository used in Milestone 3.
 * Will be replaced by a Room-backed implementation in Milestone 4.
 */
class InMemoryWishlistRepository : WishlistRepository {

    private val items = MutableStateFlow<Map<String, WishlistItem>>(emptyMap())

    override fun observeAll(): Flow<List<WishlistItem>> =
        items.map { map ->
            map.values.sortedWith(
                compareByDescending<WishlistItem> { it.isActive }
                    .thenBy { it.priority.sortOrder }
                    .thenByDescending { it.updatedAtEpochMillis }
            )
        }

    override suspend fun getById(id: String): WishlistItem? = items.value[id]

    override suspend fun upsert(item: WishlistItem) {
        items.update { current -> current + (item.id to item) }
    }

    override suspend fun delete(id: String) {
        items.update { current -> current - id }
    }
}
