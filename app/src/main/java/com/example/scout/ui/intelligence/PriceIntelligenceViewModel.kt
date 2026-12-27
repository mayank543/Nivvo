package com.example.scout.ui.intelligence

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scout.domain.model.PriceSummary
import com.example.scout.domain.pricing.PriceAnalyzer
import com.example.scout.domain.repository.PriceHistoryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PriceIntelligenceViewModel(
    priceHistoryRepository: PriceHistoryRepository
) : ViewModel() {

    val summaries: StateFlow<List<PriceSummary>> = priceHistoryRepository.observeAll()
        .map { observations -> PriceAnalyzer.summarize(observations) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    companion object {
        fun factory(priceHistoryRepository: PriceHistoryRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(PriceIntelligenceViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return PriceIntelligenceViewModel(priceHistoryRepository) as T
                }
            }
    }
}
