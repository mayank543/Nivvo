package com.example.scout.domain.filtering

import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.UserPreferences

/**
 * Pure Kotlin personal-relevance guard that hides obvious non-target spam
 * (e.g. women's/kids' apparel, home appliances like TVs or geysers) even from
 * the "All" tab — UNLESS the item matches one of the user's active wishlist items.
 */
object NoiseFilterPolicy {

    private val WOMENS_AND_KIDS_REGEX = Regex(
        pattern = """\b(women|women's|womens|woman|ladies|girls?|female|maternity|saree|sari|kurti|kurta\s+set\s+for\s+women|lehenga|salwar|dupatta|palazzo|blouse|bra|lingerie|bikini|skirt|heels|lipstick|mascara|eyeliner|kajal|foundation|bangles|earrings|necklace|handbag|kids|kid's|boys?|baby|infant|toddler|newborn|diapers?|pampers|stroller|pram)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val UNRELATED_CATEGORIES_REGEX = Regex(
        pattern = """\b(tv|television|smart\s+tv|led\s+tv|geyser|geezer|geizer|water\s*heater|air\s+conditioner|refrigerator|fridge|washing\s+machine|dishwasher|microwave|oven|mixer|grinder|juicer|blender|induction|stove|gas\s+burner|chimney|ceiling\s+fan|cooler|air\s+purifier|vacuum\s+cleaner|iron\s+box|steam\s+iron|mattress|sofa|bedsheet|curtains?|pillow|dinner\s+set|cookware|pressure\s+cooker|non[- ]?stick|tawa|kadai|mop|broom|detergent|shampoo|baby\s+wipes|grocery|atta|rice\s+\d+\s?kg|oil\s+\d+\s?l)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val MENS_EXPLICIT_REGEX = Regex(
        pattern = """\b(men|men's|mens|male|boys?\s+to\s+men)\b""",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Returns a concise reason string if the deal should be hidden as noise, or null if it should stay visible.
     * Active wishlist matches ALWAYS bypass this filter so explicit user preferences win.
     */
    fun exclusionReason(
        deal: RawDealInput,
        enrichment: ExtractedProduct?,
        evaluation: DealEvaluation,
        preferences: UserPreferences
    ): String? {
        if (evaluation.verdict.isRelevant) return null

        val text = listOfNotNull(
            enrichment?.title,
            enrichment?.category,
            deal.rawTitle,
            deal.rawText
        ).joinToString(" ")

        if (preferences.hideWomensAndKids) {
            val hit = WOMENS_AND_KIDS_REGEX.find(text)?.value
            if (hit != null) {
                // Guard against unisex/men+women titles like "Men & Women Running Shoes".
                val isUnisexWithMen = MENS_EXPLICIT_REGEX.containsMatchIn(text) &&
                    hit.lowercase() in setOf("women", "women's", "womens", "woman", "female")
                if (!isUnisexWithMen) {
                    return "Filtered: women/kids ($hit)"
                }
            }
        }

        if (preferences.hideUnrelatedCategories) {
            val hit = UNRELATED_CATEGORIES_REGEX.find(text)?.value
            if (hit != null) {
                return "Filtered: unrelated category ($hit)"
            }
        }

        return null
    }
}
