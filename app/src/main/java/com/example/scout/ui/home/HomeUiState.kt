package com.example.scout.ui.home

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.extraction.DealEntities
import com.example.scout.domain.extraction.DealTextParser
import com.example.scout.domain.extraction.PlatformSale
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.RawDealInput
import java.net.URI

enum class DealFeedFilter {
    RELEVANT,
    OTHER
}

enum class DealSortOption {
    CONFIDENCE,
    PRICE_LOW_TO_HIGH,
    DISCOUNT_HIGH_TO_LOW,
    NEWEST
}

data class DealFeedItem(
    val deal: RawDealInput,
    val enrichment: ExtractedProduct?,
    val evaluation: DealEvaluation,
    val feedbackStatus: DealFeedbackStatus? = null,
    val thumbVote: PreferenceEventType? = null,
    val isEnriching: Boolean,
    val entities: DealEntities? = null
) {
    /**
     * Resolves a clear, hype-free, URL-free product title so users instantly know what the item is.
     */
    val displayTitle: String
        get() {
            val fromEnrichment = enrichment?.title?.trim()
                ?.takeIf { it.isNotEmpty() && !DealTextParser.isGenericOrChannelTitle(it) }
            if (fromEnrichment != null) return fromEnrichment

            val cleaned = DealTextParser.cleanProductTitle(
                rawTitle = deal.rawTitle,
                rawText = deal.rawText,
                preferBody = deal.source == DealSource.NOTIFICATION
            )
            if (cleaned != null) return cleaned

            return DealFingerprinter.displayHost(openableUrl)?.let { "Product from $it" }
                ?: "Product details unavailable"
        }

    val openableUrl: String?
        get() {
            val candidate = enrichment?.canonicalUrl ?: deal.extractedUrl ?: deal.normalizedUrl
                ?: return null
            return candidate.trim().takeIf { isSafeHttpUrl(it) }
        }

    val linkLabel: String?
        get() = DealFingerprinter.displayHost(openableUrl)

    val confidenceRank: Int
        get() = when (enrichment?.confidence) {
            ExtractionConfidence.HIGH -> 0
            ExtractionConfidence.MEDIUM -> 1
            ExtractionConfidence.LOW -> 2
            null -> 3
        }

    /**
     * Gradually lowers the ranking of uninteracted deals as they age so ignored deals sink
     * naturally below fresh opportunities. Saved items stay protected.
     */
    fun freshnessPenalty(nowEpochMillis: Long): Int {
        if (feedbackStatus == DealFeedbackStatus.SAVED) return 0
        val ageHours = ((nowEpochMillis - deal.receivedAtEpochMillis).coerceAtLeast(0L)) / 3_600_000L
        return when {
            ageHours < 4L -> 0
            ageHours < 12L -> 8
            ageHours < 24L -> 18
            ageHours < 48L -> 32
            else -> 45
        }
    }

    fun effectiveRankScore(nowEpochMillis: Long): Int {
        val feedbackAdjustment = when (feedbackStatus) {
            DealFeedbackStatus.DISMISSED -> -40
            DealFeedbackStatus.PURCHASED -> -30
            else -> 0
        }
        return evaluation.score + feedbackAdjustment - freshnessPenalty(nowEpochMillis)
    }

    private fun isSafeHttpUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        val scheme = uri.scheme?.lowercase()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}

data class AddDealDraft(
    val title: String = "",
    val text: String = "",
    val error: String? = null
)

data class HomeUiState(
    val allItems: List<DealFeedItem> = emptyList(),
    val liveSales: List<PlatformSale> = emptyList(),
    val archivedItems: List<DealFeedItem> = emptyList(),
    val archivedSales: List<PlatformSale> = emptyList(),
    val hiddenNoiseCount: Int = 0,
    val filter: DealFeedFilter = DealFeedFilter.RELEVANT,
    val sortOption: DealSortOption = DealSortOption.CONFIDENCE,
    val addDealDraft: AddDealDraft? = null,
    val isRefreshing: Boolean = false,
    val nowEpochMillis: Long = System.currentTimeMillis(),
    val preferenceLearningEnabled: Boolean = false
) {
    val archivedCount: Int
        get() = archivedSales.size + archivedItems.size

    val relevantCount: Int
        get() = allItems.count { it.evaluation.verdict.isRelevant }

    val otherCount: Int
        get() = allItems.count { !it.evaluation.verdict.isRelevant }

    val bestBuyNow: DealFeedItem?
        get() = allItems
            .filter {
                it.evaluation.verdict.isRelevant &&
                    it.feedbackStatus != DealFeedbackStatus.DISMISSED &&
                    it.feedbackStatus != DealFeedbackStatus.PURCHASED
            }
            .maxWithOrNull(
                compareBy<DealFeedItem> { it.effectiveRankScore(nowEpochMillis) }
                    .thenBy { -it.evaluation.verdict.sortOrder }
                    .thenBy { -it.confidenceRank }
                    .thenBy { it.deal.receivedAtEpochMillis }
            )

    val visibleItems: List<DealFeedItem>
        get() {
            val filtered = when (filter) {
                DealFeedFilter.RELEVANT -> allItems.filter { it.evaluation.verdict.isRelevant }
                DealFeedFilter.OTHER -> allItems.filter { !it.evaluation.verdict.isRelevant }
            }
            return sortItems(filtered, sortOption, nowEpochMillis)
        }

    companion object {
        fun sortItems(
            items: List<DealFeedItem>,
            sortOption: DealSortOption,
            nowEpochMillis: Long = System.currentTimeMillis()
        ): List<DealFeedItem> =
            when (sortOption) {
                DealSortOption.CONFIDENCE -> items.sortedWith(
                    compareByDescending<DealFeedItem> { it.effectiveRankScore(nowEpochMillis) }
                        .thenBy { it.evaluation.verdict.sortOrder }
                        .thenBy { it.confidenceRank }
                        .thenByDescending { it.deal.receivedAtEpochMillis }
                )
                DealSortOption.PRICE_LOW_TO_HIGH -> items.sortedWith(
                    compareBy<DealFeedItem> { it.enrichment?.sellingPriceInr == null }
                        .thenBy { it.enrichment?.sellingPriceInr ?: Double.MAX_VALUE }
                        .thenByDescending { it.deal.receivedAtEpochMillis }
                )
                DealSortOption.DISCOUNT_HIGH_TO_LOW -> items.sortedWith(
                    compareBy<DealFeedItem> { it.enrichment?.advertisedDiscountPercent == null }
                        .thenByDescending { it.enrichment?.advertisedDiscountPercent ?: Int.MIN_VALUE }
                        .thenByDescending { it.deal.receivedAtEpochMillis }
                )
                DealSortOption.NEWEST -> items.sortedByDescending { it.deal.receivedAtEpochMillis }
            }
    }
}
