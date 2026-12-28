package com.example.scout.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scout.data.ai.SecretKeyStore
import com.example.scout.domain.learning.LlmUsageDaily
import com.example.scout.domain.learning.ModelKind
import com.example.scout.domain.learning.PreferenceEvent
import com.example.scout.domain.learning.PreferenceModelState
import com.example.scout.domain.learning.PreferenceProfile
import com.example.scout.domain.learning.PreferenceProfileBuilder
import com.example.scout.domain.learning.SharedItem
import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.repository.LlmCacheRepository
import com.example.scout.domain.repository.LlmLabelRepository
import com.example.scout.domain.repository.LlmUsageRepository
import com.example.scout.domain.repository.PreferenceEventRepository
import com.example.scout.domain.repository.PreferenceModelRepository
import com.example.scout.domain.repository.SharedItemRepository
import com.example.scout.domain.repository.UserPreferencesRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val preferenceEventRepository: PreferenceEventRepository? = null,
    private val sharedItemRepository: SharedItemRepository? = null,
    private val preferenceModelRepository: PreferenceModelRepository? = null,
    private val llmCacheRepository: LlmCacheRepository? = null,
    private val llmLabelRepository: LlmLabelRepository? = null,
    private val llmUsageRepository: LlmUsageRepository? = null,
    private val secretKeyStore: SecretKeyStore? = null
) : ViewModel() {

    private val todayKey = LocalDate.now().toString()
    private val _hasApiKey = MutableStateFlow(secretKeyStore?.hasKey() == true)
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    val uiState: StateFlow<UserPreferences> = preferencesRepository.observe().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    val preferenceEvents: StateFlow<List<PreferenceEvent>> =
        (preferenceEventRepository?.observeRecent(limit = 200) ?: flowOf(emptyList())).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val sharedItems: StateFlow<List<SharedItem>> =
        (sharedItemRepository?.observeAll() ?: flowOf(emptyList())).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val activeModelState: StateFlow<PreferenceModelState?> =
        (preferenceModelRepository?.observeActive(ModelKind.CLASSIFIER) ?: flowOf(null)).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )

    val todayLlmUsage: StateFlow<LlmUsageDaily> =
        (llmUsageRepository?.observeForDate(todayKey) ?: flowOf(LlmUsageDaily(todayKey))).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LlmUsageDaily(todayKey)
        )

    val learnedProfile: StateFlow<PreferenceProfile> = combine(
        preferenceEvents,
        uiState
    ) { events, prefs ->
        PreferenceProfileBuilder.rebuild(
            events = events,
            nowEpochMillis = System.currentTimeMillis(),
            hiddenKeys = prefs.hiddenLearnedKeys.toSet(),
            manualOverrides = prefs.manualLearnedOverrides
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PreferenceProfile()
    )

    fun setNotificationIngestionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationIngestionEnabled(enabled)
        }
    }

    fun setPackageMonitored(packageName: String, monitored: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPackageMonitored(packageName, monitored)
        }
    }

    fun setAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAlertsEnabled(enabled)
        }
    }

    fun setAlertThreshold(threshold: AlertThreshold) {
        viewModelScope.launch {
            preferencesRepository.setAlertThreshold(threshold)
        }
    }

    fun setHideWomensAndKids(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHideWomensAndKids(enabled)
        }
    }

    fun setHideUnrelatedCategories(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHideUnrelatedCategories(enabled)
        }
    }

    fun setPreferenceLearningEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPreferenceLearningEnabled(enabled)
        }
    }

    fun hideLearnedKey(prefixedKey: String) {
        viewModelScope.launch {
            preferencesRepository.setLearnedKeyHidden(prefixedKey, true)
            preferencesRepository.setManualLearnedOverride(prefixedKey, null)
        }
    }

    fun overrideLearnedWeight(prefixedKey: String, weight: Double?) {
        viewModelScope.launch {
            preferencesRepository.setLearnedKeyHidden(prefixedKey, false)
            preferencesRepository.setManualLearnedOverride(prefixedKey, weight)
        }
    }

    fun deleteSharedItem(id: String) {
        viewModelScope.launch {
            sharedItemRepository?.deleteById(id)
        }
    }

    fun deletePreferenceEvent(id: String) {
        viewModelScope.launch {
            preferenceEventRepository?.deleteById(id)
        }
    }

    fun clearPreferenceEvents() {
        viewModelScope.launch {
            preferenceEventRepository?.deleteAll()
            preferenceModelRepository?.clearAll()
        }
    }

    fun setLlmFallbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setLlmFallbackEnabled(enabled)
        }
    }

    fun setLlmCloudEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setLlmCloudEnabled(enabled)
        }
    }

    fun setGeminiModelName(modelName: String) {
        viewModelScope.launch {
            preferencesRepository.setGeminiModelName(modelName)
        }
    }

    fun setLlmDailyCap(cap: Int) {
        viewModelScope.launch {
            preferencesRepository.setLlmDailyCap(cap)
        }
    }

    fun saveApiKey(rawKey: String) {
        secretKeyStore?.saveKey(rawKey)
        _hasApiKey.value = secretKeyStore?.hasKey() == true
    }

    fun clearApiKey() {
        secretKeyStore?.clearKey()
        _hasApiKey.value = false
    }

    fun clearLlmCache() {
        viewModelScope.launch {
            llmCacheRepository?.clearAll()
            llmLabelRepository?.clearAll()
        }
    }

    companion object {
        fun factory(
            preferencesRepository: UserPreferencesRepository,
            preferenceEventRepository: PreferenceEventRepository? = null,
            sharedItemRepository: SharedItemRepository? = null,
            preferenceModelRepository: PreferenceModelRepository? = null,
            llmCacheRepository: LlmCacheRepository? = null,
            llmLabelRepository: LlmLabelRepository? = null,
            llmUsageRepository: LlmUsageRepository? = null,
            secretKeyStore: SecretKeyStore? = null
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return SettingsViewModel(
                        preferencesRepository = preferencesRepository,
                        preferenceEventRepository = preferenceEventRepository,
                        sharedItemRepository = sharedItemRepository,
                        preferenceModelRepository = preferenceModelRepository,
                        llmCacheRepository = llmCacheRepository,
                        llmLabelRepository = llmLabelRepository,
                        llmUsageRepository = llmUsageRepository,
                        secretKeyStore = secretKeyStore
                    ) as T
                }
            }
    }
}
