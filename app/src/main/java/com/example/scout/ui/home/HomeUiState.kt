package com.example.scout.ui.home

import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput

enum class DealFeedFilter {
    ALL,
    RELEVANT
}

data class DealFeedItem(
    val deal: RawDealInput,
    val enrichment: ExtractedProduct?,
    val evaluation: DealEvaluation,
    val feedbackStatus: DealFeedbackStatus? = null,
    val isEnriching: Boolean
)

data class AddDealDraft(
    val title: String = "",
    val text: String = "",
    val error: String? = null
)

data class HomeUiState(
    val allItems: List<DealFeedItem> = emptyList(),
    val filter: DealFeedFilter = DealFeedFilter.ALL,
    val addDealDraft: AddDealDraft? = null
) {
    val relevantCount: Int
        get() = allItems.count { it.evaluation.verdict.isRelevant }

    val bestBuyNow: DealFeedItem?
        get() = allItems
            .filter {
                it.evaluation.verdict.isRelevant &&
                    it.feedbackStatus != DealFeedbackStatus.DISMISSED &&
                    it.feedbackStatus != DealFeedbackStatus.PURCHASED
            }
            .minWithOrNull(
                compareBy<DealFeedItem> { it.evaluation.verdict.sortOrder }
                    .thenByDescending { it.evaluation.score }
                    .thenByDescending { it.deal.receivedAtEpochMillis }
            )

    val visibleItems: List<DealFeedItem>
        get() = when (filter) {
            DealFeedFilter.ALL -> allItems
            DealFeedFilter.RELEVANT -> allItems
                .filter { it.evaluation.verdict.isRelevant }
                .sortedWith(
                    compareBy<DealFeedItem> { it.evaluation.verdict.sortOrder }
                        .thenByDescending { it.evaluation.score }
                        .thenByDescending { it.deal.receivedAtEpochMillis }
                )
        }
}
