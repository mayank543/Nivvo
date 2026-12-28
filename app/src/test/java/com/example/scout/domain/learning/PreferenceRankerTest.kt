package com.example.scout.domain.learning

import com.example.scout.domain.extraction.DealEntities
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
import com.example.scout.domain.taxonomy.TaxonomyNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenceRankerTest {

    private fun entities(
        brand: String? = "Nike",
        group: String = "Men's Fashion",
        subcategory: String = "Shoes",
        price: Double? = 1999.0
    ): DealEntities = DealEntities(
        brand = brand,
        taxonomy = TaxonomyNode(
            domain = ProductDomain.FASHION,
            group = group,
            subcategory = subcategory,
            genderHint = DealGender.MEN,
            isAllowedByDefault = true
        ),
        gender = DealGender.MEN,
        sellingPriceInr = price,
        mrpInr = 3999.0,
        discountPercent = 50,
        materials = emptyList(),
        attributes = emptyList(),
        saleType = null
    )

    @Test
    fun step2ExplicitBuyNowAlwaysWinsOverNegativeLearnedProfile() {
        val eval = DealEvaluation(
            dealId = "d1",
            verdict = OpportunityVerdict.BUY_NOW,
            score = 88,
            matchedWishlistItemId = "w1",
            matchedWishlistTitle = "Running Shoes",
            reasons = listOf("Matches Nike")
        )
        val profile = PreferenceProfile(
            brandWeights = mapOf("Nike" to -1.0),
            totalEventsProcessed = 20
        )
        val result = PreferenceRanker.rankOne(
            evaluation = eval,
            entities = entities(brand = "Nike"),
            profile = profile,
            embeddingDelta = -0.9,
            classifier = null,
            hasVerifiedPrice = true
        )
        assertEquals(RankingStep.EXPLICIT, result.stepUsed)
        assertTrue(result.score >= 85.0)
        assertFalse(result.needsLlm)
    }

    @Test
    fun step3RulesDecideWhenBrandAndCategorySignalsAreStrong() {
        val eval = DealEvaluation(
            dealId = "d2",
            verdict = OpportunityVerdict.KEEP_WATCHING,
            score = 30,
            reasons = emptyList()
        )
        val profile = PreferenceProfile(
            brandWeights = mapOf("Nike" to 0.9),
            categoryWeights = mapOf("Fashion > Men's Fashion > Shoes" to 0.8),
            totalEventsProcessed = 10
        )
        val result = PreferenceRanker.rankOne(
            evaluation = eval,
            entities = entities(brand = "Nike"),
            profile = profile,
            embeddingDelta = 0.0,
            classifier = null,
            hasVerifiedPrice = true
        )
        assertEquals(RankingStep.RULES, result.stepUsed)
        assertTrue(result.score > 60.0)
        assertTrue(result.reasons.any { it.contains("Nike") })
    }

    @Test
    fun step4EmbeddingsDecideWhenRulesAreWeak() {
        val eval = DealEvaluation(dealId = "d3", verdict = OpportunityVerdict.NOT_RELEVANT, score = 0)
        val result = PreferenceRanker.rankOne(
            evaluation = eval,
            entities = entities(brand = "UnseenBrand"),
            profile = PreferenceProfile(totalEventsProcessed = 1),
            embeddingDelta = 0.65,
            classifier = null,
            hasVerifiedPrice = false
        )
        assertEquals(RankingStep.EMBEDDINGS, result.stepUsed)
        assertTrue(result.reasons.any { it.contains("Similar to liked") })
    }

    @Test
    fun step5ClassifierOrNeedsLlmNeverProducesZeroHiddenScore() {
        val eval = DealEvaluation(dealId = "d4", verdict = OpportunityVerdict.NOT_RELEVANT, score = 0)
        val lowClassifier = ClassifierWeights(
            weights = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -4.0),
            bias = -2.0,
            validationScore = 0.8,
            sampleCount = 20
        )
        val result = PreferenceRanker.rankOne(
            evaluation = eval,
            entities = entities(brand = "Other"),
            profile = PreferenceProfile(totalEventsProcessed = 10),
            embeddingDelta = 0.0,
            classifier = lowClassifier,
            hasVerifiedPrice = true
        )
        assertEquals(RankingStep.CLASSIFIER, result.stepUsed)
        assertTrue("Low-scored deals must stay visible with score >= 1.0", result.score >= 1.0)
        assertFalse(result.needsLlm)

        val unclear = PreferenceRanker.rankOne(
            evaluation = eval,
            entities = entities(brand = "Other"),
            profile = PreferenceProfile(),
            embeddingDelta = null,
            classifier = null,
            hasVerifiedPrice = false
        )
        assertEquals(RankingStep.NEEDS_LLM, unclear.stepUsed)
        assertTrue(unclear.needsLlm)
    }

    @Test
    fun applyExplorationPromotesUncertainTailItemsIntoTopTen() {
        data class Dummy(val id: Int, val ranked: RankedDealResult, val explored: Boolean = false)

        val items = (1..14).map { idx ->
            val score = 100.0 - idx * 5.0
            val conf = if (idx >= 12) 0.1 else 0.8
            val step = if (idx >= 12) RankingStep.NEEDS_LLM else RankingStep.RULES
            Dummy(idx, RankedDealResult(score = score, stepUsed = step, confidence = conf, reasons = emptyList()))
        }
        val adjusted = PreferenceRanker.applyExploration(
            sortedItems = items,
            resultOf = { it.ranked },
            withExplorationFlag = { it.copy(explored = true) },
            explorationSlots = 2,
            topWindow = 10
        )
        val top10Explored = adjusted.take(10).count { it.explored }
        assertEquals(2, top10Explored)
        assertEquals(items.size, adjusted.size)
    }

    @Test
    fun hashedTokenEmbeddingScoresSimilarItemsHigherThanDissimilar() = runBlocking {
        val provider = HashedTokenEmbeddingProvider()
        val a = provider.embedText("Nike navy cotton slim linen shirt men")
        val b = provider.embedText("Roadster navy cotton linen shirt men")
        val c = provider.embedText("Stainless steel kettle kitchen appliance")
        val simRelated = VectorMath.cosineSimilarity(a, b)
        val simUnrelated = VectorMath.cosineSimilarity(a, c)
        assertTrue("Expected related ($simRelated) > unrelated ($simUnrelated)", simRelated > simUnrelated)
    }
}
