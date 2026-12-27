package com.example.scout.domain.repository

import com.example.scout.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    fun observe(): Flow<UserPreferences>
    suspend fun setNotificationIngestionEnabled(enabled: Boolean)
    suspend fun setPackageMonitored(packageName: String, monitored: Boolean)
}
