package com.example.scout.data.repository

import com.example.scout.data.local.db.DealEnrichmentDao
import com.example.scout.data.local.db.RawDealDao
import com.example.scout.data.local.db.toDomain
import com.example.scout.data.local.db.toEntity
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.repository.DealRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomDealRepository(
    private val dao: RawDealDao,
    private val enrichmentDao: DealEnrichmentDao
) : DealRepository {

    override fun observeRecent(limit: Int): Flow<List<RawDealInput>> =
        dao.observeRecent(limit).map { entities -> entities.map { it.toDomain() } }

    override fun observeEnrichments(): Flow<Map<String, ExtractedProduct>> =
        enrichmentDao.observeAll().map { entities ->
            entities.associate { it.dealId to it.toDomain() }
        }

    override suspend fun insertIfNew(deal: RawDealInput): Boolean =
        dao.insertOrIgnore(deal.toEntity()) != -1L

    override suspend fun saveEnrichment(product: ExtractedProduct) {
        enrichmentDao.upsert(product.toEntity())
    }

    override suspend fun delete(id: String) {
        dao.deleteById(id)
    }
}
