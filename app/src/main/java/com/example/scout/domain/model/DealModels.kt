package com.example.scout.domain.model

enum class DealSource {
    SHARE_SHEET,
    MANUAL,
    NOTIFICATION
}

/**
 * Normalized deal message captured from any input source before product enrichment.
 * Missing fields remain null; Scout never fabricates product prices or titles.
 */
data class RawDealInput(
    val id: String,
    val source: DealSource,
    val sourcePackage: String? = null,
    val rawTitle: String? = null,
    val rawText: String,
    val extractedUrl: String? = null,
    val normalizedUrl: String? = null,
    val fingerprint: String,
    val receivedAtEpochMillis: Long
)

sealed interface DealIngestionOutcome {
    data class Saved(val deal: RawDealInput) : DealIngestionOutcome
    data class Duplicate(val fingerprint: String) : DealIngestionOutcome
    data object IgnoredEmpty : DealIngestionOutcome
}
