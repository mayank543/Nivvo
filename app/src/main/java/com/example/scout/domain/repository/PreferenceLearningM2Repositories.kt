package com.example.scout.domain.repository

import com.example.scout.domain.learning.ItemEmbedding
import com.example.scout.domain.learning.ModelKind
import com.example.scout.domain.learning.PreferenceModelState
import com.example.scout.domain.learning.SharedItem
import kotlinx.coroutines.flow.Flow

interface SharedItemRepository {
    fun observeAll(): Flow<List<SharedItem>>
    suspend fun save(item: SharedItem)
    suspend fun getById(id: String): SharedItem?
    suspend fun deleteById(id: String)
}

interface ItemEmbeddingRepository {
    fun observeBySignature(modelSignature: String): Flow<Map<String, ItemEmbedding>>
    suspend fun get(fingerprint: String, modelSignature: String): ItemEmbedding?
    suspend fun upsert(embedding: ItemEmbedding)
    suspend fun deleteStaleSignatures(activeSignature: String)
}

interface PreferenceModelRepository {
    fun observeActive(kind: ModelKind): Flow<PreferenceModelState?>
    suspend fun getActive(kind: ModelKind): PreferenceModelState?
    suspend fun saveCandidate(state: PreferenceModelState)
    suspend fun promote(state: PreferenceModelState)
    suspend fun clearAll()
}
