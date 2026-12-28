package com.example.scout.domain.learning

import com.example.scout.domain.extraction.DealEntities
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.OpportunityVerdict
import kotlin.math.abs

enum class RankingStep(val label: String) {
    EXPLICIT("Step 2 · Explicit rule"),
    RULES("Step 3 · Learned rules"),
    EMBEDDINGS("Step 4 · Similarity"),
    CLASSIFIER("Step 5 · On-device model"),
    NEEDS_LLM("Step 5 · Unclear (local)"),
    LLM("Step 6 · AI fallback")
}

data class RankedDealResult(
    val score: Double, // 0..100
    val stepUsed: RankingStep,
    val confidence: Double, // 0..1
    val reasons: List<String>,
    val needsLlm: Boolean = false,
    val isExploration: Boolean = false
)

/**
 * Pure Kotlin cascading ranker implementing Steps 2–5 (Step 1 deduplication runs at ingestion;
 * Step 6 LLM fallback is added in Milestone 3).
 *
 * Core guarantee: NEVER hides a deal solely because the learned model scored it low — only ranks
 * it lower, and reserves 1–2 exploration slots inside the top 10 so taste stays fresh.
 */
object PreferenceRanker {

    fun rankOne(
        evaluation: DealEvaluation,
        entities: DealEntities?,
        profile: PreferenceProfile,
        embeddingDelta: Double?,
        classifier: ClassifierWeights?,
        hasVerifiedPrice: Boolean,
        llmLabel: LlmLabel? = null
    ): RankedDealResult {
        // Step 2: Explicit wishlist preferences always win when decisive.
        if (evaluation.verdict == OpportunityVerdict.BUY_NOW) {
            return RankedDealResult(
                score = (85.0 + (evaluation.score / 100.0) * 15.0).coerceIn(0.0, 100.0),
                stepUsed = RankingStep.EXPLICIT,
                confidence = 0.95,
                reasons = listOfNotNull(
                    "Wishlist match: ${evaluation.matchedWishlistTitle ?: "Buy now"}"
                )
            )
        }
        if (evaluation.verdict == OpportunityVerdict.NOT_RELEVANT &&
            evaluation.reasons.any { it.startsWith("Excluded brand") || it.startsWith("Required ") }
        ) {
            return RankedDealResult(
                score = 5.0,
                stepUsed = RankingStep.EXPLICIT,
                confidence = 0.95,
                reasons = evaluation.reasons.take(1)
            )
        }

        // Step 3: Learned rule weights (brand, category, price band, discount band, gender).
        val ruleReasons = mutableListOf<String>()
        val brandW = entities?.brand?.let { profile.brandWeights[it] } ?: 0.0
        val catW = entities?.taxonomy?.path?.let { profile.categoryWeights[it] } ?: 0.0
        val priceW = entities?.sellingPriceInr?.let {
            profile.priceBandWeights[PreferenceEventFactory.priceBandFor(it)]
        } ?: 0.0
        val discountW = entities?.discountPercent?.let {
            profile.discountBandWeights[PreferenceEventFactory.discountBandFor(it)]
        } ?: 0.0
        val genderW = entities?.gender?.name?.let { profile.genderWeights[it] } ?: 0.0

        if (abs(brandW) >= 0.25) {
            val tag = if (brandW > 0) "Liked" else "Avoided"
            ruleReasons.add("$tag brand: ${entities?.brand}")
        }
        if (abs(catW) >= 0.25) {
            val tag = if (catW > 0) "Liked" else "Low interest"
            ruleReasons.add("$tag category: ${entities?.taxonomy?.subcategory?.ifBlank { entities.taxonomy.path }}")
        }
        if (abs(priceW) >= 0.25) {
            val tag = if (priceW > 0) "Preferred" else "Unusual"
            ruleReasons.add("$tag price band")
        }

        val ruleSignal = (brandW * 0.42 + catW * 0.28 + priceW * 0.14 + discountW * 0.08 + genderW * 0.08)
            .coerceIn(-1.0, 1.0)
        val wishlistBoost = if (evaluation.verdict.isRelevant) 0.18 else 0.0

        if (abs(ruleSignal) >= 0.45 && profile.totalEventsProcessed >= 3) {
            return RankedDealResult(
                score = ((0.5 + ruleSignal * 0.42 + wishlistBoost) * 100.0).coerceIn(1.0, 96.0),
                stepUsed = RankingStep.RULES,
                confidence = abs(ruleSignal).coerceIn(0.45, 0.9),
                reasons = ruleReasons.ifEmpty { listOf("Learned rule signal") }
            )
        }

        // Step 4: On-device embedding similarity delta vs liked/disliked/shared items.
        if (embeddingDelta != null && abs(embeddingDelta) >= 0.25) {
            val label = if (embeddingDelta > 0) "Similar to liked items" else "Similar to disliked items"
            return RankedDealResult(
                score = ((0.5 + embeddingDelta * 0.35 + ruleSignal * 0.15 + wishlistBoost) * 100.0)
                    .coerceIn(1.0, 94.0),
                stepUsed = RankingStep.EMBEDDINGS,
                confidence = abs(embeddingDelta).coerceIn(0.35, 0.85),
                reasons = listOf(label) + ruleReasons.take(1)
            )
        }

        // Step 5: Small on-device logistic regression classifier.
        if (classifier != null) {
            val features = PreferenceFeatures(
                brandWeight = brandW,
                categoryWeight = catW,
                priceBandWeight = priceW,
                discountBandWeight = discountW,
                genderWeight = genderW,
                embeddingDelta = embeddingDelta ?: 0.0,
                wishlistMatchScore = (evaluation.score / 100.0).coerceIn(0.0, 1.0),
                hasVerifiedPrice = if (hasVerifiedPrice) 1.0 else 0.0
            )
            val prob = classifier.predictProbability(features)
            val margin = abs(prob - 0.5)
            val isConfident = margin >= 0.15
            if (isConfident) {
                return RankedDealResult(
                    score = ((prob * 0.85 + wishlistBoost) * 100.0).coerceIn(1.0, 94.0),
                    stepUsed = RankingStep.CLASSIFIER,
                    confidence = (margin * 2.0).coerceIn(0.0, 0.9),
                    reasons = listOf("Local model (${(prob * 100).toInt()}% fit)") + ruleReasons.take(1),
                    needsLlm = false
                )
            }
            if (llmLabel != null) {
                return fromLlmLabel(llmLabel, wishlistBoost)
            }
            return RankedDealResult(
                score = ((prob * 0.85 + wishlistBoost) * 100.0).coerceIn(1.0, 94.0),
                stepUsed = RankingStep.NEEDS_LLM,
                confidence = (margin * 2.0).coerceIn(0.0, 0.9),
                reasons = listOf("Unclear fit — queued for optional LLM"),
                needsLlm = true
            )
        }

        // Step 6: Optional LLM fallback label (already cached locally).
        if (llmLabel != null) {
            return fromLlmLabel(llmLabel, wishlistBoost)
        }

        // Fallback when no classifier exists yet and earlier steps were not decisive.
        val baseScore = (50.0 + ruleSignal * 30.0 + (embeddingDelta ?: 0.0) * 20.0 + wishlistBoost * 100.0)
            .coerceIn(1.0, 92.0)
        return RankedDealResult(
            score = baseScore,
            stepUsed = RankingStep.NEEDS_LLM,
            confidence = abs(ruleSignal).coerceIn(0.0, 0.44),
            reasons = ruleReasons.ifEmpty { listOf("Limited signals yet") },
            needsLlm = true
        )
    }

    private fun fromLlmLabel(label: LlmLabel, wishlistBoost: Double): RankedDealResult =
        RankedDealResult(
            score = (label.score + wishlistBoost * 40.0).coerceIn(1.0, 95.0),
            stepUsed = RankingStep.LLM,
            confidence = label.confidence.coerceIn(0.1, 0.95),
            reasons = listOf(label.reason),
            needsLlm = false
        )

    /**
     * Re-orders [items] by learned score while reserving up to [explorationSlots] positions
     * inside the top 10 for uncertain / outside-usual-taste items so discovery never stops.
     */
    fun <T> applyExploration(
        sortedItems: List<T>,
        resultOf: (T) -> RankedDealResult,
        withExplorationFlag: (T) -> T,
        explorationSlots: Int = 2,
        topWindow: Int = 10
    ): List<T> {
        if (sortedItems.size <= topWindow || explorationSlots <= 0) return sortedItems

        val tail = sortedItems.drop(topWindow - explorationSlots)
        val candidates = tail
            .filter { resCandidate ->
                val r = resultOf(resCandidate)
                r.confidence < 0.4 && r.stepUsed != RankingStep.EXPLICIT && r.score >= 30.0
            }
            .take(explorationSlots)

        if (candidates.isEmpty()) return sortedItems

        val candidateSet = candidates.toSet()
        val remaining = sortedItems.filterNot { it in candidateSet }
        val result = remaining.toMutableList()
        candidates.forEachIndexed { idx, item ->
            val insertAt = (topWindow - candidates.size + idx).coerceIn(0, result.size)
            result.add(insertAt, withExplorationFlag(item))
        }
        return result
    }
}
