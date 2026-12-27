package com.example.scout.domain.repository

import com.example.scout.domain.model.DealFeedback
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.PriceObservation
import kotlinx.coroutines.flow.Flow

interface PriceHistoryRepository {
    fun observeAll(): Flow<List<PriceObservation>>
    suspend fun getLatestForProduct(productKey: String): PriceObservation?
    suspend fun record(observation: PriceObservation)
}

interface DealFeedbackRepository {
    fun observeAll(): Flow<Map<String, DealFeedback>>
    suspend fun setFeedback(dealId: String, status: DealFeedbackStatus?, nowEpochMillis: Long)
}
