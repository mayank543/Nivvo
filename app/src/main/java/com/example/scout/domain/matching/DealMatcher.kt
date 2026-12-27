package com.example.scout.domain.matching

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.model.WishlistPriority
import kotlin.math.roundToInt

/**
 * Pure Kotlin deterministic matcher comparing a captured deal against active wishlist items.
 *
 * Supports exact words, compounds ("t shirt" <-> "tshirt"), product synonyms
 * ("sweatpants" <-> "joggers" <-> "trackpants"), related garment styles ("t-shirt" -> "polo"),
 * and light typo tolerance ("sweat pent" -> "sweatpant").
 *
 * Core rule: discount percentage alone never makes an unrelated product relevant.
 */
object DealMatcher {

    private val STOP_WORDS = setOf(
        "a", "an", "the", "for", "and", "or", "with", "in", "on", "of", "to", "at", "by",
        "from", "deal", "offer", "sale", "discount", "price", "drop", "buy", "now", "new",
        "best", "good", "looking", "want", "preferably", "between", "under", "flat", "off",
        "rs", "inr", "mrp", "check", "this", "link"
    )

    private val TOKEN_SPLIT_REGEX = Regex("""[^\p{L}\p{N}]+""")
    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    fun evaluate(
        deal: RawDealInput,
        enrichment: ExtractedProduct?,
        wishlist: List<WishlistItem>
    ): DealEvaluation {
        val activeItems = wishlist.filter { it.isActive }
        if (activeItems.isEmpty()) {
            return DealEvaluation(
                dealId = deal.id,
                verdict = OpportunityVerdict.NOT_RELEVANT,
                reasons = listOf("No active wishlist items to match against")
            )
        }

        val candidates = activeItems.map { item ->
            scoreAgainstItem(deal, enrichment, item)
        }

        val bestRelevant = candidates
            .filter { it.evaluation.verdict.isRelevant }
            .minWithOrNull(
                compareBy<CandidateScore> { it.evaluation.verdict.sortOrder }
                    .thenBy { it.priority.sortOrder }
                    .thenByDescending { it.evaluation.score }
            )

        if (bestRelevant != null) {
            return bestRelevant.evaluation
        }

        val mostRelevantRejection = candidates
            .filter { it.topicMatched }
            .minByOrNull { it.priority.sortOrder }

        return mostRelevantRejection?.evaluation ?: DealEvaluation(
            dealId = deal.id,
            verdict = OpportunityVerdict.NOT_RELEVANT,
            reasons = listOf("Does not match any active wishlist item")
        )
    }

    private data class CandidateScore(
        val evaluation: DealEvaluation,
        val priority: WishlistPriority,
        val topicMatched: Boolean
    )

    private fun scoreAgainstItem(
        deal: RawDealInput,
        enrichment: ExtractedProduct?,
        item: WishlistItem
    ): CandidateScore {
        val dealUrl = normalizeOrNull(enrichment?.canonicalUrl ?: deal.normalizedUrl ?: deal.extractedUrl)
        val wishlistUrl = normalizeOrNull(item.productUrl)
        val exactUrlMatch = dealUrl != null && wishlistUrl != null && dealUrl == wishlistUrl

        val searchableText = buildSearchableText(deal, enrichment)
        val dealTokens = tokenizeWithCompounds(searchableText)
        val dealBrandLower = enrichment?.brand?.trim()?.lowercase()

        val titleTokens = tokenizeWithCompounds(item.title)
        val primaryTitleTokens = tokenizePrimary(item.title)
        val categoryTokens = tokenizeWithCompounds(item.category)
        val attributeTokens = tokenizeWithCompounds(item.attributes.joinToString(" "))

        // Match each unique wishlist title token via EXACT > SYNONYM > FUZZY > RELATED.
        // If a compound token (like "sweatpent" from "sweat pent") matches, prefer it cleanly.
        val compoundTitleTokens = titleTokens.filter { it !in primaryTitleTokens }
        val compoundMatches = compoundTitleTokens.mapNotNull { KeywordSynonyms.matchToken(it, dealTokens) }
        val primaryMatches = primaryTitleTokens.mapNotNull { KeywordSynonyms.matchToken(it, dealTokens) }

        val effectiveMatches = if (compoundMatches.isNotEmpty()) {
            compoundMatches + primaryMatches.filter { pm ->
                compoundMatches.none { cm -> cm.queryToken.contains(pm.queryToken) }
            }
        } else {
            primaryMatches
        }

        val categoryMatches = categoryTokens.mapNotNull { KeywordSynonyms.matchToken(it, dealTokens) }
        val attributeMatches = attributeTokens.mapNotNull { KeywordSynonyms.matchToken(it, dealTokens) }

        val effectiveQueryCount = if (compoundMatches.isNotEmpty()) {
            maxOf(effectiveMatches.size, 1)
        } else {
            primaryTitleTokens.size.coerceAtLeast(1)
        }
        val weightedCoverage = effectiveMatches.sumOf { it.kind.scoreWeight } / effectiveQueryCount
        val rawCoverage = effectiveMatches.size.toDouble() / effectiveQueryCount

        val titleHasKnownCategory = (primaryTitleTokens + compoundTitleTokens)
            .any { KeywordSynonyms.isKnownCategoryTerm(it) }
        val matchedKnownCategory = effectiveMatches
            .any { KeywordSynonyms.isKnownCategoryTerm(it.queryToken) || KeywordSynonyms.isKnownCategoryTerm(it.matchedToken) }

        val hasTopicMatch = exactUrlMatch ||
            when {
                primaryTitleTokens.isEmpty() -> false
                titleHasKnownCategory -> matchedKnownCategory
                compoundMatches.isNotEmpty() -> true
                primaryTitleTokens.size == 1 -> effectiveMatches.isNotEmpty()
                else -> rawCoverage >= 0.5 || (effectiveMatches.isNotEmpty() && categoryMatches.isNotEmpty())
            }

        if (!hasTopicMatch) {
            return CandidateScore(
                evaluation = DealEvaluation(
                    dealId = deal.id,
                    verdict = OpportunityVerdict.NOT_RELEVANT,
                    reasons = listOf("Does not match ${item.title}")
                ),
                priority = item.priority,
                topicMatched = false
            )
        }

        // 1. Excluded brands immediately disqualify this match.
        val excludedMatch = item.excludedBrands.firstOrNull { brand ->
            matchesBrand(brand, dealBrandLower, searchableText)
        }
        if (excludedMatch != null) {
            return CandidateScore(
                evaluation = DealEvaluation(
                    dealId = deal.id,
                    verdict = OpportunityVerdict.NOT_RELEVANT,
                    matchedWishlistItemId = item.id,
                    matchedWishlistTitle = item.title,
                    reasons = listOf("Excluded brand: $excludedMatch")
                ),
                priority = item.priority,
                topicMatched = true
            )
        }

        val reasons = mutableListOf<String>()
        var score = if (exactUrlMatch) {
            reasons.add("Exact link match for ${item.title}")
            60
        } else {
            val nonExactMatch = effectiveMatches.firstOrNull { it.kind != TokenMatchKind.EXACT }
            val matchLabel = when (nonExactMatch?.kind) {
                TokenMatchKind.SYNONYM -> "Matches ${item.title} (similar: ${nonExactMatch.matchedToken})"
                TokenMatchKind.RELATED -> "Related to ${item.title} (style: ${nonExactMatch.matchedToken})"
                TokenMatchKind.FUZZY -> "Matches ${item.title} (close match: ${nonExactMatch.matchedToken})"
                else -> "Matches ${item.title}"
            }
            reasons.add(matchLabel)
            (weightedCoverage * 40).roundToInt() + (categoryMatches.size * 5) + (attributeMatches.size * 5)
        }

        // 2. Preferred brands & strictness check.
        val matchedBrand = item.preferredBrands.firstOrNull { brand ->
            matchesBrand(brand, dealBrandLower, searchableText)
        }
        if (item.preferredBrands.isNotEmpty()) {
            if (matchedBrand != null) {
                score += 20
                reasons.add("$matchedBrand (preferred)")
            } else if (item.strictness.brandRequired) {
                return rejected(deal.id, item, "Required brand missing (${item.preferredBrands.joinToString("/")})")
            }
        }

        // 3. Colors, materials, and sizes.
        val matchedColor = item.preferredColors.firstOrNull { containsTerm(searchableText, it) }
        if (item.preferredColors.isNotEmpty()) {
            if (matchedColor != null) {
                score += 8
            } else if (item.strictness.colorRequired) {
                return rejected(deal.id, item, "Required color missing (${item.preferredColors.joinToString("/")})")
            }
        }

        val matchedMaterial = item.materials.firstOrNull { containsTerm(searchableText, it) }
        if (item.materials.isNotEmpty()) {
            if (matchedMaterial != null) {
                score += 8
            } else if (item.strictness.materialRequired) {
                return rejected(deal.id, item, "Required material missing (${item.materials.joinToString("/")})")
            }
        }

        val matchedSize = item.sizes.firstOrNull { containsTerm(searchableText, it) }
        if (item.sizes.isNotEmpty()) {
            if (matchedSize != null) {
                score += 8
            } else if (item.strictness.sizeRequired) {
                return rejected(deal.id, item, "Required size missing (${item.sizes.joinToString("/")})")
            }
        }

        // 4. Budget evaluation (never guess price when unverified).
        val price = enrichment?.sellingPriceInr
        val minBudget = item.budget.minInr
        val maxBudget = item.budget.maxInr
        val hasBudget = minBudget != null || maxBudget != null
        val withinBudget = price != null &&
            (minBudget == null || price >= minBudget) &&
            (maxBudget == null || price <= maxBudget)
        val overBudget = price != null && maxBudget != null && price > maxBudget
        val underMinBudget = price != null && minBudget != null && price < minBudget

        if (price != null && (overBudget || underMinBudget)) {
            if (item.strictness.budgetRequired) {
                val detail = if (overBudget) "₹${price.roundToInt()} exceeds max ₹$maxBudget"
                else "₹${price.roundToInt()} below min ₹$minBudget"
                return rejected(deal.id, item, detail)
            } else {
                val detail = if (overBudget) "Above budget (₹${price.roundToInt()} vs max ₹$maxBudget)"
                else "Below min budget (₹${price.roundToInt()})"
                reasons.add(detail)
            }
        } else if (price != null && withinBudget && hasBudget) {
            score += 15
            reasons.add("Within budget (₹${price.roundToInt()})")
        } else if (price == null) {
            reasons.add("Price not verified yet")
        }

        // 5. Per-item discount target (never a universal hardcoded threshold).
        val discount = enrichment?.advertisedDiscountPercent
        val targetDiscount = item.minDiscountPercent
        val meetsDiscountTarget = discount != null && targetDiscount != null && discount >= targetDiscount
        val hasPriceReduction = price != null && enrichment.mrpInr != null && enrichment.mrpInr > price

        if (discount != null) {
            if (targetDiscount != null) {
                if (meetsDiscountTarget) {
                    score += 20
                    reasons.add("$discount% off meets ${targetDiscount}% target")
                } else {
                    reasons.add("$discount% off (target ${targetDiscount}%+)")
                }
            } else {
                reasons.add("$discount% off")
            }
        }

        // 6. Classify deterministically.
        val isOnlyRelatedMatch = effectiveMatches.isNotEmpty() &&
            effectiveMatches.all { it.kind == TokenMatchKind.RELATED }

        val verdict = when {
            price == null -> OpportunityVerdict.KEEP_WATCHING
            overBudget || underMinBudget -> OpportunityVerdict.KEEP_WATCHING
            targetDiscount != null && !meetsDiscountTarget -> OpportunityVerdict.KEEP_WATCHING
            exactUrlMatch && (withinBudget || !hasBudget) -> OpportunityVerdict.BUY_NOW
            isOnlyRelatedMatch -> OpportunityVerdict.WORTH_CONSIDERING
            meetsDiscountTarget && (withinBudget || !hasBudget) && (rawCoverage >= 0.6 || matchedBrand != null) ->
                OpportunityVerdict.BUY_NOW
            targetDiscount == null && matchedBrand != null && (withinBudget || !hasBudget) && hasPriceReduction ->
                OpportunityVerdict.BUY_NOW
            withinBudget || !hasBudget -> OpportunityVerdict.WORTH_CONSIDERING
            else -> OpportunityVerdict.KEEP_WATCHING
        }

        return CandidateScore(
            evaluation = DealEvaluation(
                dealId = deal.id,
                verdict = verdict,
                matchedWishlistItemId = item.id,
                matchedWishlistTitle = item.title,
                score = score,
                reasons = reasons
            ),
            priority = item.priority,
            topicMatched = true
        )
    }

    private fun rejected(dealId: String, item: WishlistItem, reason: String): CandidateScore =
        CandidateScore(
            evaluation = DealEvaluation(
                dealId = dealId,
                verdict = OpportunityVerdict.NOT_RELEVANT,
                matchedWishlistItemId = item.id,
                matchedWishlistTitle = item.title,
                reasons = listOf(reason)
            ),
            priority = item.priority,
            topicMatched = true
        )

    private fun buildSearchableText(deal: RawDealInput, enrichment: ExtractedProduct?): String =
        listOfNotNull(
            enrichment?.title,
            enrichment?.brand,
            enrichment?.category,
            enrichment?.description,
            deal.rawTitle,
            deal.rawText
        )
            .joinToString(" ")
            .replace(URL_REGEX, " ")
            .lowercase()

    private fun matchesBrand(
        brand: String,
        dealBrandLower: String?,
        searchableText: String
    ): Boolean {
        val target = brand.trim().lowercase()
        if (target.isEmpty()) return false
        if (dealBrandLower != null && dealBrandLower == target) return true
        return containsTerm(searchableText, target)
    }

    private fun containsTerm(searchableText: String, rawTerm: String): Boolean {
        val term = rawTerm.trim().lowercase()
        if (term.isEmpty()) return false
        val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(term)}(?![\p{L}\p{N}])""")
        return pattern.containsMatchIn(searchableText)
    }

    private fun tokenizePrimary(text: String): List<String> =
        text.lowercase()
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.isNotEmpty() && it !in STOP_WORDS }
            .map(::stemLightly)

    private fun tokenizeWithCompounds(text: String): Set<String> {
        val raw = text.lowercase()
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.isNotEmpty() && it !in STOP_WORDS }
        val stemmed = raw.map(::stemLightly)
        return KeywordSynonyms.addCompounds(raw) + KeywordSynonyms.addCompounds(stemmed)
    }

    private fun stemLightly(token: String): String = when {
        token.length > 4 && token.endsWith("ies") -> token.dropLast(3) + "y"
        token.length > 4 && token.endsWith("es") && !token.endsWith("shoes") -> token.dropLast(2)
        token.length > 3 && token.endsWith("s") && !token.endsWith("ss") -> token.dropLast(1)
        else -> token
    }

    private fun normalizeOrNull(url: String?): String? =
        url?.let { DealFingerprinter.normalizeUrl(it) }
}
