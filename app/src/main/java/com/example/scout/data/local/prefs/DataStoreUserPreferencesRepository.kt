package com.example.scout.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.scout.data.local.db.StringListCodec
import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.MonitoredApp
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val STORE_NAME = "scout_user_preferences"
private const val MAX_ALERTED_FINGERPRINTS = 300
private const val MAX_ARCHIVED_DEAL_IDS = 300

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = STORE_NAME
)

class DataStoreUserPreferencesRepository(
    private val context: Context
) : UserPreferencesRepository {

    private object Keys {
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val NOTIFICATION_INGESTION_ENABLED = booleanPreferencesKey("notification_ingestion_enabled")
        val MONITORED_PACKAGES = stringSetPreferencesKey("monitored_packages")
        val ALERTS_ENABLED = booleanPreferencesKey("alerts_enabled")
        val ALERT_THRESHOLD = stringPreferencesKey("alert_threshold")
        val ALERTED_FINGERPRINTS = stringPreferencesKey("alerted_fingerprints")
        val HIDE_WOMENS_AND_KIDS = booleanPreferencesKey("hide_womens_and_kids")
        val HIDE_UNRELATED_CATEGORIES = booleanPreferencesKey("hide_unrelated_categories")
        val ARCHIVED_DEAL_IDS = stringPreferencesKey("archived_deal_ids")
        val PREFERENCE_LEARNING_ENABLED = booleanPreferencesKey("preference_learning_enabled")
        val HIDDEN_LEARNED_KEYS = stringPreferencesKey("hidden_learned_keys")
        val MANUAL_LEARNED_OVERRIDES = stringPreferencesKey("manual_learned_overrides")
        val LLM_FALLBACK_ENABLED = booleanPreferencesKey("llm_fallback_enabled")
        val LLM_CLOUD_ENABLED = booleanPreferencesKey("llm_cloud_enabled")
        val GEMINI_MODEL_NAME = stringPreferencesKey("gemini_model_name")
        val LLM_DAILY_CAP = intPreferencesKey("llm_daily_cap")
    }

    override fun observe(): Flow<UserPreferences> =
        context.userPreferencesDataStore.data.map { prefs ->
            val thresholdName = prefs[Keys.ALERT_THRESHOLD]
            val threshold = AlertThreshold.entries.firstOrNull { it.name == thresholdName }
                ?: AlertThreshold.BUY_NOW_ONLY
            val fingerprints = prefs[Keys.ALERTED_FINGERPRINTS]
                ?.let(StringListCodec::decode)
                ?: emptyList()

            val archivedIds = prefs[Keys.ARCHIVED_DEAL_IDS]
                ?.let(StringListCodec::decode)
                ?: emptyList()

            val hiddenKeys = prefs[Keys.HIDDEN_LEARNED_KEYS]
                ?.let(StringListCodec::decode)
                ?: emptyList()
            val overrides = prefs[Keys.MANUAL_LEARNED_OVERRIDES]
                ?.let(StringListCodec::decode)
                ?.mapNotNull { entry ->
                    val sep = entry.lastIndexOf('=')
                    if (sep <= 0) return@mapNotNull null
                    val key = entry.substring(0, sep)
                    val value = entry.substring(sep + 1).toDoubleOrNull() ?: return@mapNotNull null
                    key to value
                }
                ?.toMap()
                ?: emptyMap()

            UserPreferences(
                currencyCode = prefs[Keys.CURRENCY_CODE] ?: "INR",
                notificationIngestionEnabled = prefs[Keys.NOTIFICATION_INGESTION_ENABLED] ?: false,
                monitoredPackages = prefs[Keys.MONITORED_PACKAGES] ?: MonitoredApp.defaultPackages,
                alertsEnabled = prefs[Keys.ALERTS_ENABLED] ?: false,
                alertThreshold = threshold,
                alertedFingerprints = fingerprints,
                hideWomensAndKids = prefs[Keys.HIDE_WOMENS_AND_KIDS] ?: true,
                hideUnrelatedCategories = prefs[Keys.HIDE_UNRELATED_CATEGORIES] ?: true,
                archivedDealIds = archivedIds,
                preferenceLearningEnabled = prefs[Keys.PREFERENCE_LEARNING_ENABLED] ?: false,
                hiddenLearnedKeys = hiddenKeys,
                manualLearnedOverrides = overrides,
                llmFallbackEnabled = prefs[Keys.LLM_FALLBACK_ENABLED] ?: false,
                llmCloudEnabled = prefs[Keys.LLM_CLOUD_ENABLED] ?: false,
                geminiModelName = prefs[Keys.GEMINI_MODEL_NAME]
                    ?.takeIf { it.isNotBlank() }
                    ?: UserPreferences.DEFAULT_GEMINI_MODEL,
                llmDailyCap = (prefs[Keys.LLM_DAILY_CAP] ?: UserPreferences.DEFAULT_LLM_DAILY_CAP)
                    .coerceIn(1, 500)
            )
        }

    override suspend fun setNotificationIngestionEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_INGESTION_ENABLED] = enabled
        }
    }

    override suspend fun setPackageMonitored(packageName: String, monitored: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.MONITORED_PACKAGES] ?: MonitoredApp.defaultPackages
            prefs[Keys.MONITORED_PACKAGES] = if (monitored) {
                current + packageName
            } else {
                current - packageName
            }
        }
    }

    override suspend fun setAlertsEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.ALERTS_ENABLED] = enabled
        }
    }

    override suspend fun setAlertThreshold(threshold: AlertThreshold) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.ALERT_THRESHOLD] = threshold.name
        }
    }

    override suspend fun setHideWomensAndKids(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.HIDE_WOMENS_AND_KIDS] = enabled
        }
    }

    override suspend fun setHideUnrelatedCategories(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.HIDE_UNRELATED_CATEGORIES] = enabled
        }
    }

    override suspend fun recordAlertSent(fingerprint: String) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.ALERTED_FINGERPRINTS]
                ?.let(StringListCodec::decode)
                ?.filterNot { it == fingerprint }
                ?: emptyList()
            val updated = (current + fingerprint).takeLast(MAX_ALERTED_FINGERPRINTS)
            prefs[Keys.ALERTED_FINGERPRINTS] = StringListCodec.encode(updated)
        }
    }

    override suspend fun archiveDealIds(dealIds: List<String>) {
        if (dealIds.isEmpty()) return
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.ARCHIVED_DEAL_IDS]
                ?.let(StringListCodec::decode)
                ?.filterNot { it in dealIds }
                ?: emptyList()
            val updated = (current + dealIds.distinct()).takeLast(MAX_ARCHIVED_DEAL_IDS)
            prefs[Keys.ARCHIVED_DEAL_IDS] = StringListCodec.encode(updated)
        }
    }

    override suspend fun restoreDealIds(dealIds: List<String>) {
        if (dealIds.isEmpty()) return
        val toRemove = dealIds.toSet()
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.ARCHIVED_DEAL_IDS]
                ?.let(StringListCodec::decode)
                ?: emptyList()
            val updated = current.filterNot { it in toRemove }
            prefs[Keys.ARCHIVED_DEAL_IDS] = StringListCodec.encode(updated)
        }
    }

    override suspend fun setPreferenceLearningEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.PREFERENCE_LEARNING_ENABLED] = enabled
        }
    }

    override suspend fun setLearnedKeyHidden(key: String, hidden: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_LEARNED_KEYS]
                ?.let(StringListCodec::decode)
                ?.filterNot { it == key }
                ?: emptyList()
            val updated = if (hidden) current + key else current
            prefs[Keys.HIDDEN_LEARNED_KEYS] = StringListCodec.encode(updated)
        }
    }

    override suspend fun setManualLearnedOverride(key: String, weight: Double?) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.MANUAL_LEARNED_OVERRIDES]
                ?.let(StringListCodec::decode)
                ?.filterNot { it.startsWith("$key=") }
                ?: emptyList()
            val updated = if (weight != null) {
                current + "$key=${weight.coerceIn(-1.0, 1.0)}"
            } else {
                current
            }
            prefs[Keys.MANUAL_LEARNED_OVERRIDES] = StringListCodec.encode(updated)
        }
    }

    override suspend fun setLlmFallbackEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.LLM_FALLBACK_ENABLED] = enabled
        }
    }

    override suspend fun setLlmCloudEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.LLM_CLOUD_ENABLED] = enabled
        }
    }

    override suspend fun setGeminiModelName(modelName: String) {
        val cleaned = modelName.trim().ifEmpty { UserPreferences.DEFAULT_GEMINI_MODEL }
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.GEMINI_MODEL_NAME] = cleaned
        }
    }

    override suspend fun setLlmDailyCap(cap: Int) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.LLM_DAILY_CAP] = cap.coerceIn(1, 500)
        }
    }
}
