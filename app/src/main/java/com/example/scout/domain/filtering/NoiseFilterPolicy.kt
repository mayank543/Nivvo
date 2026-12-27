package com.example.scout.domain.filtering

import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.UserPreferences

/**
 * Pure Kotlin personal-relevance guard using an allowlist approach:
 * when enabled, the feed keeps only men's/unisex clothing, footwear, fashion accessories,
 * and men's grooming / dermatologist skincare products — hiding food, appliances, electronics,
 * and unrelated promos without needing an endless blocklist.
 *
 * Active wishlist matches ALWAYS bypass this filter so explicit user preferences win.
 */
object NoiseFilterPolicy {

    private val WOMENS_AND_KIDS_REGEX = Regex(
        pattern = """\b(women|women's|womens|woman|ladies|girls?|female|maternity|saree|sari|kurti|kurta\s+set\s+for\s+women|lehenga|salwar|dupatta|palazzo|blouse|bra|lingerie|bikini|skirt|heels|lipstick|mascara|eyeliner|kajal|foundation|concealer|blush|bangles|earrings|necklace|handbag|kids|kid's|boys?|baby|infant|toddler|newborn|diapers?|pampers|stroller|pram)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val MENS_EXPLICIT_REGEX = Regex(
        pattern = """\b(men|men's|mens|male)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val ALLOWED_CLOTHING_AND_FOOTWEAR_REGEX = Regex(
        pattern = """\b(t-?shirts?|tee|tees|polo|polos|shirts?|oxford|flannel|trousers?|pants?|chinos?|jeans?|denim|joggers?|sweatpants?|track\s*pants?|cargos?|shorts?|lower|lowers|jackets?|hoodies?|sweatshirts?|blazers?|coats?|suits?|sweaters?|cardigans?|windcheaters?|pullovers?|overshirts?|kurtas?|vests?|boxers?|briefs?|innerwear|underwear|socks?|activewear|topwear|bottomwear|outerwear|apparel|clothing|fashion|shoes?|sneakers?|loafers?|boots?|sandals?|sliders?|slippers?|footwear|derby|brogues?)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val ALLOWED_FASHION_ACCESSORIES_REGEX = Regex(
        pattern = """\b(watch(?:es)?|belts?|wallets?|backpacks?|sunglasses|caps?|hats?|ties?|cufflinks?|sling\s+bag|messenger\s+bag|laptop\s+bag|duffel\s+bag)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val ALLOWED_GROOMING_AND_DERM_REGEX = Regex(
        pattern = """\b(face\s*wash|facewash|cleansers?|moisturizers?|moisturisers?|sunscreens?|spf\s*\d*|serums?|toners?|exfoliators?|scrubs?|niacinamide|salicylic|retinol|hyaluronic|glycolic|benzoyl|azelaic|adapalene|dermat(?:ologist)?|skincare|skin\s*care|grooming|lip\s*balm|eye\s*cream|face\s*cream|night\s*cream|day\s*cream|hand\s*cream|body\s*cream|gel\s*cream|barrier\s*cream|repair\s*cream|cold\s*cream|acne|pimple|dandruff|ketoconazole|minoxidil|shampoo|conditioner|hair\s*oil|hair\s*serum|hair\s*wax|hair\s*clay|hair\s*gel|pomade|body\s*wash|shower\s*gel|bath\s*soap|cleansing\s*oil|body\s*oil|body\s*lotion|face\s*lotion|beard|trimmers?|razors?|shaving|shave|aftershave|underarm|roll[- ]?on|deodorants?|deo|perfumes?|colognes?|edp|edt|fragrances?|body\s*spray|cerave|cetaphil|minimalist|derma\s*co|neutrogena|la\s*roche[- ]?posay|bioderma|re'?equil|beardo|ustraa|bombay\s*shaving|gillette)\b""",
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
            enrichment?.brand,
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
            val isAllowed = ALLOWED_CLOTHING_AND_FOOTWEAR_REGEX.containsMatchIn(text) ||
                ALLOWED_FASHION_ACCESSORIES_REGEX.containsMatchIn(text) ||
                ALLOWED_GROOMING_AND_DERM_REGEX.containsMatchIn(text)
            if (!isAllowed) {
                return "Filtered: outside men's fashion & grooming"
            }
        }

        return null
    }
}
