package com.example.scout.domain.repository

import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import kotlinx.coroutines.flow.Flow

interface DealRepository {
    fun observeRecent(limit: Int = 100): Flow<List<RawDealInput>>
    fun observeEnrichments(): Flow<Map<String, ExtractedProduct>>
    suspend fun insertIfNew(deal: RawDealInput): Boolean
    suspend fun saveEnrichment(product: ExtractedProduct)
    suspend fun delete(id: String)
}
