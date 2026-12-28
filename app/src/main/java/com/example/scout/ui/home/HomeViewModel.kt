package com.example.scout.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.scout.data.alerts.ScoutNotifier
import com.example.scout.domain.alerts.AlertDecision
import com.example.scout.domain.alerts.AlertPolicy
import com.example.scout.domain.extraction.DealEntityExtractor
import com.example.scout.domain.extraction.PlatformSale
import com.example.scout.domain.extraction.PlatformSaleDetector
import com.example.scout.domain.extraction.ProductEnricher
import com.example.scout.domain.filtering.NoiseFilterPolicy
import com.example.scout.domain.ingestion.IngestRawDealUseCase
import com.example.scout.domain.learning.ClassifierWeights
import com.example.scout.domain.learning.HashedTokenEmbeddingProvider
import com.example.scout.domain.learning.ItemEmbedding
import com.example.scout.domain.learning.LlmLabel
import com.example.scout.domain.learning.ModelKind
import com.example.scout.domain.learning.PreferenceEvent
import com.example.scout.domain.learning.PreferenceEventFactory
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.learning.PreferenceModelState
import com.example.scout.domain.learning.PreferenceProfileBuilder
import com.example.scout.domain.learning.PreferenceRanker
import com.example.scout.domain.learning.SharedItem
import com.example.scout.domain.learning.SharedItemIntent
import com.example.scout.domain.learning.VectorMath
import com.example.scout.domain.matching.DealMatcher
import com.example.scout.domain.model.DealFeedback
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.EnrichmentOutcome
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.pricing.PriceAnalyzer
import com.example.scout.domain.repository.DealFeedbackRepository
import com.example.scout.domain.repository.DealRepository
import com.example.scout.domain.repository.ItemEmbeddingRepository
import com.example.scout.domain.repository.LlmLabelRepository
import com.example.scout.domain.repository.PreferenceEventRepository
import com.example.scout.domain.repository.PreferenceModelRepository
import com.example.scout.domain.repository.PriceHistoryRepository
import com.example.scout.domain.repository.SharedItemRepository
import com.example.scout.domain.repository.UserPreferencesRepository
import com.example.scout.domain.repository.WishlistRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
    private val preferenceEventRepository: PreferenceEventRepository? = null,
    private val sharedItemRepository: SharedItemRepository? = null,
    private val itemEmbeddingRepository: ItemEmbeddingRepository? = null,
    private val preferenceModelRepository: PreferenceModelRepository? = null,
    private val llmLabelRepository: LlmLabelRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val addDealDraft = MutableStateFlow<AddDealDraft?>(null)
    private val enrichingDealIds = MutableStateFlow<Set<String>>(emptySet())
    private val activeFilter = MutableStateFlow(DealFeedFilter.RELEVANT)
    private val activeSort = MutableStateFlow(DealSortOption.CONFIDENCE)
    private val refreshTick = MutableStateFlow(0)
    private val isRefreshing = MutableStateFlow(false)

    private data class UiControls(
        val filter: DealFeedFilter,
        val sortOption: DealSortOption,
        val draft: AddDealDraft?,
        val loadingIds: Set<String>,
        val preferences: UserPreferences,
        val refreshTick: Int,
        val isRefreshing: Boolean
    )

    private data class LearningSnapshot(
        val events: List<PreferenceEvent>,
        val sharedItems: List<SharedItem>,
        val embeddings: Map<String, ItemEmbedding>,
        val activeModel: PreferenceModelState?,
        val llmLabels: Map<String, LlmLabel>
    )

    private val eventsFlow = preferenceEventRepository?.observeRecent() ?: flowOf(emptyList())
    private val sharedFlow = sharedItemRepository?.observeAll() ?: flowOf(emptyList())
    private val fallbackEmbeddingSig = HashedTokenEmbeddingProvider().modelSignature
    private val embeddingsFlow = itemEmbeddingRepository?.observeBySignature(fallbackEmbeddingSig)
        ?: flowOf(emptyMap())
    private val modelFlow = preferenceModelRepository?.observeActive(ModelKind.CLASSIFIER)
        ?: flowOf(null)
    private val llmLabelsFlow = llmLabelRepository?.observeAll() ?: flowOf(emptyMap())

    private val learningFlow = combine(
        eventsFlow,
        sharedFlow,
        embeddingsFlow,
        modelFlow,
        llmLabelsFlow
    ) { events, shared, embeddings, model, llmLabels ->
        LearningSnapshot(events, shared, embeddings, model, llmLabels)
    }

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
            preferencesRepository.observe(),
            refreshTick,
            isRefreshing
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            UiControls(
                filter = values[0] as DealFeedFilter,
                sortOption = values[1] as DealSortOption,
                draft = values[2] as AddDealDraft?,
                loadingIds = values[3] as Set<String>,
                preferences = values[4] as UserPreferences,
                refreshTick = values[5] as Int,
                isRefreshing = values[6] as Boolean
            )
        },
        learningFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val deals = values[0] as List<RawDealInput>
        @Suppress("UNCHECKED_CAST")
        val enrichments = values[1] as Map<String, ExtractedProduct>
        @Suppress("UNCHECKED_CAST")
        val wishlist = values[2] as List<WishlistItem>
        @Suppress("UNCHECKED_CAST")
        val feedbackMap = values[3] as Map<String, DealFeedback>
        val controls = values[4] as UiControls
        val learning = values[5] as LearningSnapshot

        val learningEnabled = controls.preferences.preferenceLearningEnabled
        val now = clock()

        // Keep the latest THUMBS_UP / THUMBS_DOWN per fingerprint.
        val latestVoteByFingerprint = mutableMapOf<String, PreferenceEventType>()
        for (event in learning.events) {
            if (event.fingerprint !in latestVoteByFingerprint &&
                (event.eventType == PreferenceEventType.THUMBS_UP ||
                    event.eventType == PreferenceEventType.THUMBS_DOWN)
            ) {
                latestVoteByFingerprint[event.fingerprint] = event.eventType
            }
        }

        val profile = if (learningEnabled) {
            PreferenceProfileBuilder.rebuild(
                events = learning.events,
                nowEpochMillis = now,
                hiddenKeys = controls.preferences.hiddenLearnedKeys.toSet(),
                manualOverrides = controls.preferences.manualLearnedOverrides
            )
        } else {
            null
        }
        val activeClassifier = if (learningEnabled) {
            learning.activeModel?.let { ClassifierWeights.fromJson(it.weightsJson) }
        } else {
            null
        }

        val likedFingerprints = if (learningEnabled) {
            (learning.events.filter {
                it.eventType in setOf(
                    PreferenceEventType.THUMBS_UP,
                    PreferenceEventType.SAVE,
                    PreferenceEventType.PURCHASED
                )
            }.map { it.fingerprint } + learning.sharedItems.filter {
                it.intent == SharedItemIntent.LIKE_STYLE || it.intent == SharedItemIntent.WANT_SIMILAR
            }.map { it.fingerprint }).toSet()
        } else {
            emptySet()
        }
        val dislikedFingerprints = if (learningEnabled) {
            (learning.events.filter {
                it.eventType in setOf(PreferenceEventType.THUMBS_DOWN, PreferenceEventType.DISMISS)
            }.map { it.fingerprint } + learning.sharedItems.filter {
                it.intent == SharedItemIntent.NOT_MY_STYLE
            }.map { it.fingerprint }).toSet()
        } else {
            emptySet()
        }

        val visibleItems = mutableListOf<DealFeedItem>()
        val detectedSales = mutableListOf<PlatformSale>()
        val archivedItems = mutableListOf<DealFeedItem>()
        val archivedSalesRaw = mutableListOf<PlatformSale>()
        var hiddenNoise = 0
        val wishlistById = wishlist.associateBy { it.id }
        val archivedSet = controls.preferences.archivedDealIds.toSet()

        for (deal in deals) {
            val enrichment = enrichments[deal.id]
            val evaluation = DealMatcher.evaluate(deal, enrichment, wishlist)
            val entities = DealEntityExtractor.extract(deal, enrichment)

            if (deal.id in archivedSet) {
                val archivedSale = if (!evaluation.verdict.isRelevant) {
                    PlatformSaleDetector.detect(deal, enrichment)
                } else {
                    null
                }
                if (archivedSale != null) {
                    archivedSalesRaw.add(archivedSale)
                } else {
                    archivedItems.add(
                        DealFeedItem(
                            deal = deal,
                            enrichment = enrichment,
                            evaluation = evaluation,
                            feedbackStatus = feedbackMap[deal.id]?.status,
                            thumbVote = latestVoteByFingerprint[deal.fingerprint],
                            isEnriching = deal.id in controls.loadingIds,
                            entities = entities
                        )
                    )
                }
                continue
            }

            val matchedItem = evaluation.matchedWishlistItemId?.let { wishlistById[it] }
            if (NoiseFilterPolicy.isExcludedByWomensOrKids(deal, enrichment, controls.preferences, matchedItem)) {
                hiddenNoise++
                continue
            }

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
                preferences = controls.preferences,
                matchedWishlistItem = matchedItem
            )
            if (noiseReason != null) {
                hiddenNoise++
                continue
            }

            val rankedResult = if (learningEnabled && profile != null) {
                val candVec = learning.embeddings[deal.fingerprint]?.vector
                val embDelta = if (candVec != null && (likedFingerprints.isNotEmpty() || dislikedFingerprints.isNotEmpty())) {
                    val posVecs = (likedFingerprints - deal.fingerprint).mapNotNull { learning.embeddings[it]?.vector }
                    val negVecs = (dislikedFingerprints - deal.fingerprint).mapNotNull { learning.embeddings[it]?.vector }
                    if (posVecs.isEmpty() && negVecs.isEmpty()) null
                    else VectorMath.tasteDelta(candVec, posVecs, negVecs)
                } else {
                    null
                }
                PreferenceRanker.rankOne(
                    evaluation = evaluation,
                    entities = entities,
                    profile = profile,
                    embeddingDelta = embDelta,
                    classifier = activeClassifier,
                    hasVerifiedPrice = enrichment?.sellingPriceInr != null,
                    llmLabel = if (controls.preferences.llmFallbackEnabled) {
                        learning.llmLabels[deal.fingerprint]
                    } else {
                        null
                    }
                )
            } else {
                null
            }

            visibleItems.add(
                DealFeedItem(
                    deal = deal,
                    enrichment = enrichment,
                    evaluation = evaluation,
                    feedbackStatus = feedbackMap[deal.id]?.status,
                    thumbVote = latestVoteByFingerprint[deal.fingerprint],
                    isEnriching = deal.id in controls.loadingIds,
                    entities = entities,
                    rankedResult = rankedResult
                )
            )
        }

        val liveSales = PlatformSaleDetector.groupActiveSales(detectedSales, nowEpochMillis = now)
        val archivedSales = PlatformSaleDetector.groupActiveSales(
            sales = archivedSalesRaw,
            nowEpochMillis = now,
            maxAgeMillis = 365L * 24L * 60L * 60L * 1000L
        )

        HomeUiState(
            allItems = visibleItems,
            liveSales = liveSales,
            archivedItems = archivedItems,
            archivedSales = archivedSales,
            hiddenNoiseCount = hiddenNoise,
            filter = controls.filter,
            sortOption = controls.sortOption,
            addDealDraft = controls.draft,
            isRefreshing = controls.isRefreshing,
            nowEpochMillis = now,
            preferenceLearningEnabled = learningEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            try {
                refreshTick.update { it + 1 }
                delay(400)
            } finally {
                isRefreshing.value = false
            }
        }
    }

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
        val current = addDealDraft.value ?: return
        if (current.text.trim().isEmpty()) {
            addDealDraft.value = current.copy(error = emptyErrorMessage)
            return
        }
        viewModelScope.launch {
            val outcome = ingestRawDealUseCase(
                source = DealSource.MANUAL,
                rawTitle = current.title,
                rawText = current.text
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
        val item = uiState.value.allItems.firstOrNull { it.deal.id == dealId }
        val rank = currentRankOf(dealId)
        val baselineRank = uiState.value.baselineRankOf(dealId)
        viewModelScope.launch {
            val now = clock()
            feedbackRepository.setFeedback(dealId, next, now)
            if (item != null) {
                val eventType = when (next) {
                    DealFeedbackStatus.SAVED -> PreferenceEventType.SAVE
                    DealFeedbackStatus.PURCHASED -> PreferenceEventType.PURCHASED
                    DealFeedbackStatus.DISMISSED -> PreferenceEventType.DISMISS
                    null -> if (current == DealFeedbackStatus.SAVED) PreferenceEventType.UNSAVE else null
                }
                if (eventType != null) {
                    logEventIfEnabled(item, eventType, rank, baselineRank, now)
                }
            }
        }
    }

    fun recordDealOpen(item: DealFeedItem) {
        val rank = currentRankOf(item.deal.id)
        val baselineRank = uiState.value.baselineRankOf(item.deal.id)
        viewModelScope.launch {
            logEventIfEnabled(item, PreferenceEventType.OPEN, rank, baselineRank, clock())
        }
    }

    fun recordThumbVote(item: DealFeedItem, isUp: Boolean) {
        val eventType = if (isUp) PreferenceEventType.THUMBS_UP else PreferenceEventType.THUMBS_DOWN
        val rank = currentRankOf(item.deal.id)
        val baselineRank = uiState.value.baselineRankOf(item.deal.id)
        viewModelScope.launch {
            logEventIfEnabled(item, eventType, rank, baselineRank, clock())
        }
    }

    fun recordStaleIgnoredIfEligible() {
        val state = uiState.value
        if (!state.preferenceLearningEnabled || preferenceEventRepository == null) return
        val now = clock()
        val staleCutoff = now - 24L * 3_600_000L
        val candidates = state.visibleItems.mapIndexedNotNull { index, item ->
            val hasInteraction = item.feedbackStatus != null || item.thumbVote != null
            if (!hasInteraction && item.deal.receivedAtEpochMillis <= staleCutoff) {
                Triple(item, index + 1, state.baselineRankOf(item.deal.id))
            } else {
                null
            }
        }
        if (candidates.isEmpty()) return
        viewModelScope.launch {
            for ((item, rank, baseline) in candidates) {
                val event = PreferenceEventFactory.create(
                    itemId = item.deal.id,
                    fingerprint = item.deal.fingerprint,
                    eventType = PreferenceEventType.IGNORE,
                    entities = item.entities,
                    title = item.displayTitle,
                    rankAtEvent = rank,
                    baselineRankAtEvent = baseline,
                    nowEpochMillis = now
                )
                preferenceEventRepository.recordIfAbsent(event)
            }
        }
    }

    fun deleteDeal(id: String) {
        viewModelScope.launch {
            preferencesRepository.restoreDealIds(listOf(id))
            dealRepository.delete(id)
        }
    }

    fun deleteDealIds(dealIds: List<String>) {
        viewModelScope.launch {
            preferencesRepository.restoreDealIds(dealIds)
            dealIds.forEach { dealRepository.delete(it) }
        }
    }

    fun archiveDealIds(dealIds: List<String>) {
        if (dealIds.isEmpty()) return
        val snapshot = uiState.value.allItems.associateBy { it.deal.id }
        viewModelScope.launch {
            val now = clock()
            preferencesRepository.archiveDealIds(dealIds)
            dealIds.forEach { id ->
                snapshot[id]?.let {
                    logEventIfEnabled(
                        it,
                        PreferenceEventType.ARCHIVE,
                        currentRankOf(id),
                        uiState.value.baselineRankOf(id),
                        now
                    )
                }
            }
        }
    }

    fun restoreDealIds(dealIds: List<String>) {
        if (dealIds.isEmpty()) return
        val snapshot = uiState.value.archivedItems.associateBy { it.deal.id }
        viewModelScope.launch {
            val now = clock()
            preferencesRepository.restoreDealIds(dealIds)
            dealIds.forEach { id ->
                snapshot[id]?.let {
                    logEventIfEnabled(it, PreferenceEventType.RESTORE, null, null, now)
                }
            }
        }
    }

    private fun currentRankOf(dealId: String): Int? {
        val index = uiState.value.visibleItems.indexOfFirst { it.deal.id == dealId }
        return if (index >= 0) index + 1 else null
    }

    private suspend fun logEventIfEnabled(
        item: DealFeedItem,
        eventType: PreferenceEventType,
        rank: Int?,
        baselineRank: Int?,
        nowEpochMillis: Long
    ) {
        val repo = preferenceEventRepository ?: return
        if (!uiState.value.preferenceLearningEnabled) return
        val event = PreferenceEventFactory.create(
            itemId = item.deal.id,
            fingerprint = item.deal.fingerprint,
            eventType = eventType,
            entities = item.entities,
            title = item.displayTitle,
            rankAtEvent = rank,
            baselineRankAtEvent = baselineRank,
            nowEpochMillis = nowEpochMillis
        )
        repo.record(event)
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
            notifier: ScoutNotifier?,
            preferenceEventRepository: PreferenceEventRepository? = null,
            sharedItemRepository: SharedItemRepository? = null,
            itemEmbeddingRepository: ItemEmbeddingRepository? = null,
            preferenceModelRepository: PreferenceModelRepository? = null,
            llmLabelRepository: LlmLabelRepository? = null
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
                    notifier = notifier,
                    preferenceEventRepository = preferenceEventRepository,
                    sharedItemRepository = sharedItemRepository,
                    itemEmbeddingRepository = itemEmbeddingRepository,
                    preferenceModelRepository = preferenceModelRepository,
                    llmLabelRepository = llmLabelRepository
                ) as T
            }
        }
    }
}
