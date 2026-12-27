package com.example.scout.ui.home

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.RawDealInput
import java.net.URI

enum class DealFeedFilter {
    RELEVANT,
    ALL
}

enum class DealSortOption {
    CONFIDENCE,
    PRICE_LOW_TO_HIGH,
    DISCOUNT_HIGH_TO_LOW,
    NEWEST
}

private val STRIP_URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

data class DealFeedItem(
    val deal: RawDealInput,
    val enrichment: ExtractedProduct?,
    val evaluation: DealEvaluation,
    val feedbackStatus: DealFeedbackStatus? = null,
    val isEnriching: Boolean
) {
    /**
     * Resolves a clear, URL-free product title so users immediately know what each deal is.
     */
    val displayTitle: String
        get() {
            val fromEnrichment = enrichment?.title?.trim()?.takeIf { it.isNotEmpty() }
            if (fromEnrichment != null) return fromEnrichment

            val fromRawTitle = deal.rawTitle
                ?.replace(STRIP_URL_REGEX, " ")
                ?.replace(Regex("""\s+"""), " ")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            if (fromRawTitle != null) return fromRawTitle

            val fromRawText = deal.rawText
                .replace(STRIP_URL_REGEX, " ")
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                ?.take(100)
            if (fromRawText != null) return fromRawText

            return DealFingerprinter.displayHost(openableUrl)?.let { "Product from $it" }
                ?: "Untitled deal"
        }

    /**
     * Returns a validated http/https URL safe to launch in a browser or retailer app.
     */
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
    val filter: DealFeedFilter = DealFeedFilter.RELEVANT,
    val sortOption: DealSortOption = DealSortOption.CONFIDENCE,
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
                    .thenBy { it.confidenceRank }
                    .thenByDescending { it.deal.receivedAtEpochMillis }
            )

    val visibleItems: List<DealFeedItem>
        get() {
            val filtered = when (filter) {
                DealFeedFilter.ALL -> allItems
                DealFeedFilter.RELEVANT -> allItems.filter { it.evaluation.verdict.isRelevant }
            }
            return sortItems(filtered, sortOption)
        }

    companion object {
        fun sortItems(items: List<DealFeedItem>, sortOption: DealSortOption): List<DealFeedItem> =
            when (sortOption) {
                DealSortOption.CONFIDENCE -> items.sortedWith(
                    compareBy<DealFeedItem> { it.evaluation.verdict.sortOrder }
                        .thenByDescending { it.evaluation.score }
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
