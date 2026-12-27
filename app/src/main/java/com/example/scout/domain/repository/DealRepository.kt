package com.example.scout.domain.repository

import com.example.scout.domain.model.RawDealInput
import kotlinx.coroutines.flow.Flow

interface DealRepository {
    fun observeRecent(limit: Int = 100): Flow<List<RawDealInput>>
    suspend fun insertIfNew(deal: RawDealInput): Boolean
    suspend fun delete(id: String)
}
