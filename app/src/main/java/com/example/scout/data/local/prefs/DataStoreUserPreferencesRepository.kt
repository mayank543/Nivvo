package com.example.scout.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.scout.domain.model.MonitoredApp
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val STORE_NAME = "scout_user_preferences"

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
    }

    override fun observe(): Flow<UserPreferences> =
        context.userPreferencesDataStore.data.map { prefs ->
            UserPreferences(
                currencyCode = prefs[Keys.CURRENCY_CODE] ?: "INR",
                notificationIngestionEnabled = prefs[Keys.NOTIFICATION_INGESTION_ENABLED] ?: false,
                monitoredPackages = prefs[Keys.MONITORED_PACKAGES] ?: MonitoredApp.defaultPackages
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
}
