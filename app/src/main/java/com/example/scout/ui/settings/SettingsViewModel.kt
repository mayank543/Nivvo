package com.example.scout.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<UserPreferences> = preferencesRepository.observe().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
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

    companion object {
        fun factory(preferencesRepository: UserPreferencesRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return SettingsViewModel(preferencesRepository) as T
                }
            }
    }
}
