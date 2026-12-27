package com.example.scout.data.repository

import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.repository.DealRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory deal repository for unit tests and Compose previews.
 */
class InMemoryDealRepository : DealRepository {

    private val items = MutableStateFlow<List<RawDealInput>>(emptyList())

    override fun observeRecent(limit: Int): Flow<List<RawDealInput>> =
        items.map { list ->
            list.sortedByDescending { it.receivedAtEpochMillis }.take(limit)
        }

    override suspend fun insertIfNew(deal: RawDealInput): Boolean {
        var inserted = false
        items.update { current ->
            if (current.any { it.fingerprint == deal.fingerprint }) {
                current
            } else {
                inserted = true
                current + deal
            }
        }
        return inserted
    }

    override suspend fun delete(id: String) {
        items.update { current -> current.filterNot { it.id == id } }
    }
}
