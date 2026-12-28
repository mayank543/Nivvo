package com.example.scout.data.repository

import com.example.scout.data.local.db.PreferenceEventDao
import com.example.scout.data.local.db.toDomain
import com.example.scout.data.local.db.toEntity
import com.example.scout.domain.learning.PreferenceEvent
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.repository.PreferenceEventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class RoomPreferenceEventRepository(
    private val dao: PreferenceEventDao
) : PreferenceEventRepository {

    override fun observeRecent(limit: Int): Flow<List<PreferenceEvent>> =
        dao.observeRecent(limit).map { entities -> entities.map { it.toDomain() } }

    override suspend fun record(event: PreferenceEvent) {
        dao.insert(event.toEntity())
    }

    override suspend fun recordIfAbsent(event: PreferenceEvent): Boolean {
        if (dao.hasEvent(event.fingerprint, event.eventType)) return false
        dao.insert(event.toEntity())
        return true
    }

    override suspend fun hasEvent(fingerprint: String, eventType: PreferenceEventType): Boolean =
        dao.hasEvent(fingerprint, eventType)

    override suspend fun deleteById(id: String) {
        dao.deleteById(id)
    }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }
}

class InMemoryPreferenceEventRepository : PreferenceEventRepository {
    private val items = MutableStateFlow<List<PreferenceEvent>>(emptyList())

    override fun observeRecent(limit: Int): Flow<List<PreferenceEvent>> =
        items.map { list -> list.sortedByDescending { it.createdAtEpochMillis }.take(limit) }

    override suspend fun record(event: PreferenceEvent) {
        items.update { it + event }
    }

    override suspend fun recordIfAbsent(event: PreferenceEvent): Boolean {
        if (hasEvent(event.fingerprint, event.eventType)) return false
        record(event)
        return true
    }

    override suspend fun hasEvent(fingerprint: String, eventType: PreferenceEventType): Boolean =
        items.value.any { it.fingerprint == fingerprint && it.eventType == eventType }

    override suspend fun deleteById(id: String) {
        items.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun deleteAll() {
        items.value = emptyList()
    }
}
