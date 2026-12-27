package com.example.scout.data.repository

import com.example.scout.data.local.db.DealFeedbackDao
import com.example.scout.data.local.db.DealFeedbackEntity
import com.example.scout.data.local.db.PriceObservationDao
import com.example.scout.data.local.db.toDomain
import com.example.scout.data.local.db.toEntity
import com.example.scout.domain.model.DealFeedback
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.PriceObservation
import com.example.scout.domain.repository.DealFeedbackRepository
import com.example.scout.domain.repository.PriceHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class RoomPriceHistoryRepository(
    private val dao: PriceObservationDao
) : PriceHistoryRepository {

    override fun observeAll(): Flow<List<PriceObservation>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getLatestForProduct(productKey: String): PriceObservation? =
        dao.getLatestForProduct(productKey)?.toDomain()

    override suspend fun record(observation: PriceObservation) {
        dao.insert(observation.toEntity())
    }
}

class RoomDealFeedbackRepository(
    private val dao: DealFeedbackDao
) : DealFeedbackRepository {

    override fun observeAll(): Flow<Map<String, DealFeedback>> =
        dao.observeAll().map { entities ->
            entities.associate { it.dealId to it.toDomain() }
        }

    override suspend fun setFeedback(
        dealId: String,
        status: DealFeedbackStatus?,
        nowEpochMillis: Long
    ) {
        if (status == null) {
            dao.deleteByDealId(dealId)
        } else {
            dao.upsert(
                DealFeedbackEntity(
                    dealId = dealId,
                    status = status,
                    updatedAtEpochMillis = nowEpochMillis
                )
            )
        }
    }
}

class InMemoryPriceHistoryRepository : PriceHistoryRepository {
    private val items = MutableStateFlow<List<PriceObservation>>(emptyList())

    override fun observeAll(): Flow<List<PriceObservation>> =
        items.map { list -> list.sortedByDescending { it.observedAtEpochMillis } }

    override suspend fun getLatestForProduct(productKey: String): PriceObservation? =
        items.value
            .filter { it.productKey == productKey }
            .maxByOrNull { it.observedAtEpochMillis }

    override suspend fun record(observation: PriceObservation) {
        items.update { it + observation }
    }
}

class InMemoryDealFeedbackRepository : DealFeedbackRepository {
    private val state = MutableStateFlow<Map<String, DealFeedback>>(emptyMap())

    override fun observeAll(): Flow<Map<String, DealFeedback>> = state

    override suspend fun setFeedback(
        dealId: String,
        status: DealFeedbackStatus?,
        nowEpochMillis: Long
    ) {
        state.update { current ->
            if (status == null) current - dealId
            else current + (dealId to DealFeedback(dealId, status, nowEpochMillis))
        }
    }
}
