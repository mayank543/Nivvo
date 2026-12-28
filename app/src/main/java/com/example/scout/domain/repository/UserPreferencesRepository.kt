package com.example.scout.domain.repository

import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    fun observe(): Flow<UserPreferences>
    suspend fun setNotificationIngestionEnabled(enabled: Boolean)
    suspend fun setPackageMonitored(packageName: String, monitored: Boolean)
    suspend fun setAlertsEnabled(enabled: Boolean)
    suspend fun setAlertThreshold(threshold: AlertThreshold)
    suspend fun setHideWomensAndKids(enabled: Boolean)
    suspend fun setHideUnrelatedCategories(enabled: Boolean)
    suspend fun recordAlertSent(fingerprint: String)
    suspend fun archiveDealIds(dealIds: List<String>)
    suspend fun restoreDealIds(dealIds: List<String>)
    suspend fun setPreferenceLearningEnabled(enabled: Boolean)
    suspend fun setLearnedKeyHidden(key: String, hidden: Boolean)
    suspend fun setManualLearnedOverride(key: String, weight: Double?)
    suspend fun setLlmFallbackEnabled(enabled: Boolean)
    suspend fun setLlmCloudEnabled(enabled: Boolean)
    suspend fun setGeminiModelName(modelName: String)
    suspend fun setLlmDailyCap(cap: Int)
}
