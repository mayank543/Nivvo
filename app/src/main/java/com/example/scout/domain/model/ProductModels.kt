package com.example.scout.domain.model

enum class ExtractionSource {
    JSON_LD,
    OPEN_GRAPH,
    TEXT_HEURISTIC
}

enum class ExtractionConfidence {
    HIGH,
    MEDIUM,
    LOW
}

/**
 * Structured product and offer facts extracted from a deal source or webpage.
 * Missing or unverified fields always remain null.
 */
data class ExtractedProduct(
    val dealId: String,
    val title: String? = null,
    val brand: String? = null,
    val category: String? = null,
    val description: String? = null,
    val sellingPriceInr: Double? = null,
    val mrpInr: Double? = null,
    val advertisedDiscountPercent: Int? = null,
    val retailer: String? = null,
    val imageUrl: String? = null,
    val canonicalUrl: String? = null,
    val source: ExtractionSource,
    val confidence: ExtractionConfidence,
    val provenance: String,
    val extractedAtEpochMillis: Long
)

sealed interface PageFetchResult {
    data class Html(val finalUrl: String, val body: String) : PageFetchResult
    data class Blocked(val reason: String) : PageFetchResult
    data class Failed(val reason: String) : PageFetchResult
}

sealed interface EnrichmentOutcome {
    data class Enriched(val product: ExtractedProduct) : EnrichmentOutcome
    data class NoData(val reason: String) : EnrichmentOutcome
}
