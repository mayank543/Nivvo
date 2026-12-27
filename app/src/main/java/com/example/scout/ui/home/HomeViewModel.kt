package com.example.scout.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scout.data.alerts.ScoutNotifier
import com.example.scout.domain.alerts.AlertDecision
import com.example.scout.domain.alerts.AlertPolicy
import com.example.scout.domain.extraction.PlatformSale
import com.example.scout.domain.extraction.PlatformSaleDetector
import com.example.scout.domain.extraction.ProductEnricher
import com.example.scout.domain.filtering.NoiseFilterPolicy
import com.example.scout.domain.ingestion.IngestRawDealUseCase
import com.example.scout.domain.matching.DealMatcher
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.EnrichmentOutcome
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.pricing.PriceAnalyzer
import com.example.scout.domain.repository.DealFeedbackRepository
import com.example.scout.domain.repository.DealRepository
import com.example.scout.domain.repository.PriceHistoryRepository
import com.example.scout.domain.repository.UserPreferencesRepository
import com.example.scout.domain.repository.WishlistRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val dealRepository: DealRepository,
    private val wishlistRepository: WishlistRepository,
    private val priceHistoryRepository: PriceHistoryRepository,
    private val feedbackRepository: DealFeedbackRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val ingestRawDealUseCase: IngestRawDealUseCase,
    private val productEnricher: ProductEnricher,
    private val notifier: ScoutNotifier? = null,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val addDealDraft = MutableStateFlow<AddDealDraft?>(null)
    private val enrichingDealIds = MutableStateFlow<Set<String>>(emptySet())
    private val activeFilter = MutableStateFlow(DealFeedFilter.RELEVANT)
    private val activeSort = MutableStateFlow(DealSortOption.CONFIDENCE)

    private data class UiControls(
        val filter: DealFeedFilter,
        val sortOption: DealSortOption,
        val draft: AddDealDraft?,
        val loadingIds: Set<String>,
        val preferences: UserPreferences
    )

    val uiState: StateFlow<HomeUiState> = combine(
        dealRepository.observeRecent(),
        dealRepository.observeEnrichments(),
        wishlistRepository.observeAll(),
        feedbackRepository.observeAll(),
        combine(
            activeFilter,
            activeSort,
            addDealDraft,
            enrichingDealIds,
            preferencesRepository.observe()
        ) { filter, sort, draft, loading, prefs ->
            UiControls(filter, sort, draft, loading, prefs)
        }
    ) { deals, enrichments, wishlist, feedbackMap, controls ->
        val visibleItems = mutableListOf<DealFeedItem>()
        val detectedSales = mutableListOf<PlatformSale>()
        var hiddenNoise = 0
        val now = clock()

        for (deal in deals) {
            val enrichment = enrichments[deal.id]
            val evaluation = DealMatcher.evaluate(deal, enrichment, wishlist)

            if (!evaluation.verdict.isRelevant) {
                val sale = PlatformSaleDetector.detect(deal, enrichment)
                if (sale != null) {
                    detectedSales.add(sale)
                    continue
                }
            }

            val noiseReason = NoiseFilterPolicy.exclusionReason(
                deal = deal,
                enrichment = enrichment,
                evaluation = evaluation,
                preferences = controls.preferences
            )
            if (noiseReason != null) {
                hiddenNoise++
            } else {
                visibleItems.add(
                    DealFeedItem(
                        deal = deal,
                        enrichment = enrichment,
                        evaluation = evaluation,
                        feedbackStatus = feedbackMap[deal.id]?.status,
                        isEnriching = deal.id in controls.loadingIds
                    )
                )
            }
        }

        val liveSales = PlatformSaleDetector.groupActiveSales(detectedSales, nowEpochMillis = now)

        HomeUiState(
            allItems = visibleItems,
            liveSales = liveSales,
            hiddenNoiseCount = hiddenNoise,
            filter = controls.filter,
            sortOption = controls.sortOption,
            addDealDraft = controls.draft
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun selectFilter(filter: DealFeedFilter) {
        activeFilter.value = filter
    }

    fun selectSort(sortOption: DealSortOption) {
        activeSort.value = sortOption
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
                    val product = outcome.product
                    dealRepository.saveEnrichment(product)

                    val productKey = PriceAnalyzer.deriveProductKey(product)
                    val latest = priceHistoryRepository.getLatestForProduct(productKey)
                    PriceAnalyzer.toObservationOrNull(product, latest)?.let { observation ->
                        priceHistoryRepository.record(observation)
                    }

                    val activeNotifier = notifier
                    if (activeNotifier != null) {
                        val prefs = preferencesRepository.observe().first()
                        val wishlist = wishlistRepository.observeAll().first()
                        val feedback = feedbackRepository.observeAll().first()[deal.id]?.status
                        val evaluation = DealMatcher.evaluate(deal, product, wishlist)
                        val decision = AlertPolicy.decide(deal.fingerprint, evaluation, feedback, prefs)
                        if (decision is AlertDecision.Send &&
                            activeNotifier.showDealAlert(deal, product, evaluation, decision.channel)
                        ) {
                            preferencesRepository.recordAlertSent(deal.fingerprint)
                        }
                    }
                }
                onOutcome(outcome)
            } finally {
                enrichingDealIds.update { it - deal.id }
            }
        }
    }

    fun toggleFeedback(dealId: String, clicked: DealFeedbackStatus, current: DealFeedbackStatus?) {
        val next = if (current == clicked) null else clicked
        viewModelScope.launch {
            feedbackRepository.setFeedback(dealId, next, clock())
        }
    }

    fun deleteDeal(id: String) {
        viewModelScope.launch {
            dealRepository.delete(id)
        }
    }

    fun dismissLiveSale(dealIds: List<String>) {
        viewModelScope.launch {
            dealIds.forEach { dealRepository.delete(it) }
        }
    }

    companion object {
        fun factory(
            dealRepository: DealRepository,
            wishlistRepository: WishlistRepository,
            priceHistoryRepository: PriceHistoryRepository,
            feedbackRepository: DealFeedbackRepository,
            preferencesRepository: UserPreferencesRepository,
            ingestRawDealUseCase: IngestRawDealUseCase,
            productEnricher: ProductEnricher,
            notifier: ScoutNotifier?
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return HomeViewModel(
                    dealRepository = dealRepository,
                    wishlistRepository = wishlistRepository,
                    priceHistoryRepository = priceHistoryRepository,
                    feedbackRepository = feedbackRepository,
                    preferencesRepository = preferencesRepository,
                    ingestRawDealUseCase = ingestRawDealUseCase,
                    productEnricher = productEnricher,
                    notifier = notifier
                ) as T
            }
        }
    }
}
