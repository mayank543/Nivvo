package com.example.scout.data.repository

import com.example.scout.data.local.db.ItemEmbeddingDao
import com.example.scout.data.local.db.PreferenceModelStateDao
import com.example.scout.data.local.db.SharedItemDao
import com.example.scout.data.local.db.toDomain
import com.example.scout.data.local.db.toEntity
import com.example.scout.domain.learning.ItemEmbedding
import com.example.scout.domain.learning.ModelKind
import com.example.scout.domain.learning.PreferenceModelState
import com.example.scout.domain.learning.SharedItem
import com.example.scout.domain.repository.ItemEmbeddingRepository
import com.example.scout.domain.repository.PreferenceModelRepository
import com.example.scout.domain.repository.SharedItemRepository
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class RoomSharedItemRepository(
    private val dao: SharedItemDao
) : SharedItemRepository {
    override fun observeAll(): Flow<List<SharedItem>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun save(item: SharedItem) {
        dao.upsert(item.toEntity())
    }

    override suspend fun getById(id: String): SharedItem? = dao.getById(id)?.toDomain()

    override suspend fun deleteById(id: String) {
        val existing = dao.getById(id)
        existing?.localImagePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteById(id)
    }
}

class RoomItemEmbeddingRepository(
    private val dao: ItemEmbeddingDao
) : ItemEmbeddingRepository {
    override fun observeBySignature(modelSignature: String): Flow<Map<String, ItemEmbedding>> =
        dao.observeBySignature(modelSignature).map { entities ->
            entities.associate { it.fingerprint to it.toDomain() }
        }

    override suspend fun get(fingerprint: String, modelSignature: String): ItemEmbedding? =
        dao.get(fingerprint, modelSignature)?.toDomain()

    override suspend fun upsert(embedding: ItemEmbedding) {
        dao.upsert(embedding.toEntity())
    }

    override suspend fun deleteStaleSignatures(activeSignature: String) {
        dao.deleteStaleSignatures(activeSignature)
    }
}

class RoomPreferenceModelRepository(
    private val dao: PreferenceModelStateDao
) : PreferenceModelRepository {
    override fun observeActive(kind: ModelKind): Flow<PreferenceModelState?> =
        dao.observeActive(kind).map { it?.toDomain() }

    override suspend fun getActive(kind: ModelKind): PreferenceModelState? =
        dao.getActive(kind)?.toDomain()

    override suspend fun saveCandidate(state: PreferenceModelState) {
        dao.insert(state.copy(isActive = false).toEntity())
    }

    override suspend fun promote(state: PreferenceModelState) {
        dao.promote(state.copy(isActive = true).toEntity())
    }

    override suspend fun clearAll() {
        dao.deleteAll()
    }
}

class InMemorySharedItemRepository : SharedItemRepository {
    private val items = MutableStateFlow<List<SharedItem>>(emptyList())
    override fun observeAll(): Flow<List<SharedItem>> =
        items.map { list -> list.sortedByDescending { it.createdAtEpochMillis } }
    override suspend fun save(item: SharedItem) {
        items.update { list -> list.filterNot { it.id == item.id || it.fingerprint == item.fingerprint } + item }
    }
    override suspend fun getById(id: String): SharedItem? = items.value.firstOrNull { it.id == id }
    override suspend fun deleteById(id: String) {
        items.update { list -> list.filterNot { it.id == id } }
    }
}

class InMemoryItemEmbeddingRepository : ItemEmbeddingRepository {
    private val map = MutableStateFlow<Map<Pair<String, String>, ItemEmbedding>>(emptyMap())
    override fun observeBySignature(modelSignature: String): Flow<Map<String, ItemEmbedding>> =
        map.map { all ->
            all.filterKeys { it.second == modelSignature }.mapKeys { it.key.first }
        }
    override suspend fun get(fingerprint: String, modelSignature: String): ItemEmbedding? =
        map.value[fingerprint to modelSignature]
    override suspend fun upsert(embedding: ItemEmbedding) {
        map.update { it + ((embedding.fingerprint to embedding.modelSignature) to embedding) }
    }
    override suspend fun deleteStaleSignatures(activeSignature: String) {
        map.update { all -> all.filterKeys { it.second == activeSignature } }
    }
}

class InMemoryPreferenceModelRepository : PreferenceModelRepository {
    private val states = MutableStateFlow<List<PreferenceModelState>>(emptyList())
    override fun observeActive(kind: ModelKind): Flow<PreferenceModelState?> =
        states.map { list -> list.lastOrNull { it.kind == kind && it.isActive } }
    override suspend fun getActive(kind: ModelKind): PreferenceModelState? =
        states.value.lastOrNull { it.kind == kind && it.isActive }
    override suspend fun saveCandidate(state: PreferenceModelState) {
        states.update { it + state.copy(isActive = false) }
    }
    override suspend fun promote(state: PreferenceModelState) {
        states.update { list ->
            list.map { if (it.kind == state.kind) it.copy(isActive = false) else it } +
                state.copy(isActive = true)
        }
    }
    override suspend fun clearAll() {
        states.value = emptyList()
    }
}
