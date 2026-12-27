package com.example.scout.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scout.domain.extraction.ProductEnricher
import com.example.scout.domain.ingestion.IngestRawDealUseCase
import com.example.scout.domain.matching.DealMatcher
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.EnrichmentOutcome
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.repository.DealRepository
import com.example.scout.domain.repository.WishlistRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val dealRepository: DealRepository,
    wishlistRepository: WishlistRepository,
    private val ingestRawDealUseCase: IngestRawDealUseCase,
    private val productEnricher: ProductEnricher
) : ViewModel() {

    private val addDealDraft = MutableStateFlow<AddDealDraft?>(null)
    private val enrichingDealIds = MutableStateFlow<Set<String>>(emptySet())
    private val activeFilter = MutableStateFlow(DealFeedFilter.ALL)

    val uiState: StateFlow<HomeUiState> = combine(
        dealRepository.observeRecent(),
        dealRepository.observeEnrichments(),
        wishlistRepository.observeAll(),
        enrichingDealIds,
        combine(activeFilter, addDealDraft) { filter, draft -> filter to draft }
    ) { deals, enrichments, wishlist, loadingIds, (filter, draft) ->
        val feedItems = deals.map { deal ->
            val enrichment = enrichments[deal.id]
            DealFeedItem(
                deal = deal,
                enrichment = enrichment,
                evaluation = DealMatcher.evaluate(deal, enrichment, wishlist),
                isEnriching = deal.id in loadingIds
            )
        }
        HomeUiState(
            allItems = feedItems,
            filter = filter,
            addDealDraft = draft
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun selectFilter(filter: DealFeedFilter) {
        activeFilter.value = filter
    }

    fun openAddDealSheet() {
        addDealDraft.value = AddDealDraft()
    }

    fun dismissAddDealSheet() {
        addDealDraft.value = null
    }

    fun updateDraft(transform: (AddDealDraft) -> AddDealDraft) {
        addDealDraft.update { current -> current?.let(transform) }
    }

    fun saveManualDeal(
        emptyErrorMessage: String,
        onOutcome: (DealIngestionOutcome) -> Unit
    ) {
        val draft = addDealDraft.value ?: return
        if (draft.text.isBlank()) {
            addDealDraft.value = draft.copy(error = emptyErrorMessage)
            return
        }
        viewModelScope.launch {
            val outcome = ingestRawDealUseCase(
                source = DealSource.MANUAL,
                rawTitle = draft.title,
                rawText = draft.text
            )
            addDealDraft.value = null
            onOutcome(outcome)
        }
    }

    fun enrichDeal(
        deal: RawDealInput,
        onOutcome: (EnrichmentOutcome) -> Unit
    ) {
        if (deal.id in enrichingDealIds.value) return
        enrichingDealIds.update { it + deal.id }
        viewModelScope.launch {
            try {
                val outcome = productEnricher.enrich(deal)
                if (outcome is EnrichmentOutcome.Enriched) {
                    dealRepository.saveEnrichment(outcome.product)
                }
                onOutcome(outcome)
            } finally {
                enrichingDealIds.update { it - deal.id }
            }
        }
    }

    fun deleteDeal(id: String) {
        viewModelScope.launch {
            dealRepository.delete(id)
        }
    }

    companion object {
        fun factory(
            dealRepository: DealRepository,
            wishlistRepository: WishlistRepository,
            ingestRawDealUseCase: IngestRawDealUseCase,
            productEnricher: ProductEnricher
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return HomeViewModel(
                    dealRepository = dealRepository,
                    wishlistRepository = wishlistRepository,
                    ingestRawDealUseCase = ingestRawDealUseCase,
                    productEnricher = productEnricher
                ) as T
            }
        }
    }
}
