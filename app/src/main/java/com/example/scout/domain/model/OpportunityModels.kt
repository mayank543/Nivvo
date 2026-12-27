package com.example.scout.domain.model

enum class OpportunityVerdict(val sortOrder: Int) {
    BUY_NOW(0),
    WORTH_CONSIDERING(1),
    KEEP_WATCHING(2),
    NOT_RELEVANT(3);

    val isRelevant: Boolean get() = this != NOT_RELEVANT
}

/**
 * Result of deterministically evaluating a captured deal against the user's active wishlist.
 */
data class DealEvaluation(
    val dealId: String,
    val verdict: OpportunityVerdict,
    val matchedWishlistItemId: String? = null,
    val matchedWishlistTitle: String? = null,
    val score: Int = 0,
    val reasons: List<String> = emptyList()
) {
    val explanation: String
        get() = reasons.joinToString(" • ")
}
