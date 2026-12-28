package com.example.scout.domain.learning

enum class LlmProvider(val wireName: String) {
    NANO("NANO"),
    GEMINI_REST("GEMINI_REST")
}

/**
 * Privacy-safe deal representation sent to an LLM (on-device or cloud).
 * Never contains raw notification text, greetings, emails, phone numbers, OTPs, or account IDs.
 */
data class SanitizedDealPayload(
    val fingerprint: String,
    val title: String,
    val brand: String? = null,
    val category: String? = null,
    val gender: String? = null,
    val retailer: String? = null,
    val sellingPriceInr: Double? = null,
    val mrpInr: Double? = null,
    val discountPercent: Int? = null,
    val materials: List<String> = emptyList(),
    val attributes: List<String> = emptyList(),
    val saleType: String? = null
)

data class LlmCacheEntry(
    val requestHash: String,
    val responseJson: String,
    val provider: LlmProvider,
    val modelName: String,
    val createdAtEpochMillis: Long,
    val expiresAtEpochMillis: Long
)

/**
 * Tag-only cache entry reused across similar items.
 * Never stores or reuses like/dislike verdicts.
 */
data class LlmTagCacheEntry(
    val normalizedKey: String,
    val brand: String? = null,
    val category: String? = null,
    val gender: String? = null,
    val styleTags: List<String> = emptyList(),
    val updatedAtEpochMillis: Long
)

/**
 * Saved LLM evaluation verdict used both to rank unclear deals and to distill labels
 * back into the local logistic regression classifier.
 */
data class LlmLabel(
    val fingerprint: String,
    val score: Double, // 0..100
    val confidence: Double, // 0..1
    val reason: String,
    val provider: LlmProvider,
    val modelName: String,
    val brand: String? = null,
    val category: String? = null,
    val gender: String? = null,
    val createdAtEpochMillis: Long
)

data class LlmUsageDaily(
    val dateKey: String,
    val nanoCalls: Int = 0,
    val cloudCalls: Int = 0,
    val cacheHits: Int = 0,
    val failedCalls: Int = 0,
    val itemsEvaluated: Int = 0
)

data class LlmBatchItemResult(
    val fingerprint: String,
    val score: Double, // 0..100
    val confidence: Double, // 0..1
    val reason: String,
    val brand: String? = null,
    val category: String? = null,
    val gender: String? = null,
    val styleTags: List<String> = emptyList()
)

data class LlmRunSummary(
    val nanoCallsUsed: Int = 0,
    val cloudCallsUsed: Int = 0,
    val cacheHits: Int = 0,
    val labeledCount: Int = 0,
    val cappedOut: Boolean = false
)
