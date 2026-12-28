package com.example.scout.domain.repository

import com.example.scout.domain.learning.PreferenceEvent
import com.example.scout.domain.learning.PreferenceEventType
import kotlinx.coroutines.flow.Flow

interface PreferenceEventRepository {
    fun observeRecent(limit: Int = 500): Flow<List<PreferenceEvent>>
    suspend fun record(event: PreferenceEvent)
    suspend fun recordIfAbsent(event: PreferenceEvent): Boolean
    suspend fun hasEvent(fingerprint: String, eventType: PreferenceEventType): Boolean
    suspend fun deleteById(id: String)
    suspend fun deleteAll()
}
