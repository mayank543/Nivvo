package com.example.scout.domain.filtering

import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.model.WishlistItem

/**
 * Pure Kotlin personal-relevance guard using an allowlist approach:
 * when enabled, the feed keeps only men's/unisex clothing, footwear, fashion accessories,
 * and men's grooming / dermatologist skincare products — hiding food, appliances, electronics,
 * and unrelated promos without needing an endless blocklist.
 *
 * Active wishlist matches bypass the category allowlist (so explicit non-fashion wishes work),
 * while women's/kids' filtering is only bypassed if the matched wishlist item itself asks for
 * women's/kids' products.
 */
object NoiseFilterPolicy {

    private val WOMENS_AND_KIDS_REGEX = Regex(
        pattern = """\b(women|women's|womens|woman|woman's|womans|womenswear|ladies|girls?|female|maternity|bridal|saree|sari|kurti|anarkali|kurta\s+set\s+for\s+women|lehenga|salwar|dupatta|palazzo|blouse|bra|sports\s+bra|lingerie|bikini|panty|panties|camisole|shapewear|nighty|nightwear|leggings?|jeggings?|crop\s+top|skirt|tunic|stole|heels|lipstick|mascara|eyeliner|kajal|foundation|concealer|blush|bangles|earrings|necklace|handbag|clovia|zivame|enamor|amante|soie|biba|libas|aurelia|anouk|sangria|urbanic|savana|global\s+desi|w\s+for\s+woman|lakme|maybelline|swiss\s+beauty|sugar\s+cosmetics|kay\s+beauty|nyx|renee|kids|kid's|boys?|baby|infant|toddler|newborn|diapers?|pampers|stroller|pram)\b""",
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
     * Returns the matched women's/kids' token if [text] targets women/kids (and is not explicitly
     * unisex with "men"), or null otherwise. Reused by [com.example.scout.domain.extraction.PlatformSaleDetector].
     */
    fun womensOrKidsHit(text: String): String? {
        val hit = WOMENS_AND_KIDS_REGEX.find(text)?.value ?: return null
        val isUnisexWithMen = MENS_EXPLICIT_REGEX.containsMatchIn(text) &&
            hit.lowercase() in setOf("women", "women's", "womens", "woman", "woman's", "womans", "female")
        return if (isUnisexWithMen) null else hit
    }

    /**
     * Returns true when the women's/kids' guard rejects [deal] (even if it loosely matched a
     * men's/unisex wishlist item). Only bypassed when the matched wishlist item itself asks for
     * women's/kids' products.
     */
    fun isExcludedByWomensOrKids(
        deal: RawDealInput,
        enrichment: ExtractedProduct?,
        preferences: UserPreferences,
        matchedWishlistItem: WishlistItem? = null
    ): Boolean {
        if (!preferences.hideWomensAndKids) return false
        val wishlistAsksForWomensOrKids = matchedWishlistItem != null &&
            WOMENS_AND_KIDS_REGEX.containsMatchIn("${matchedWishlistItem.title} ${matchedWishlistItem.category}")
        if (wishlistAsksForWomensOrKids) return false
        val text = listOfNotNull(
            enrichment?.title,
            enrichment?.brand,
            enrichment?.category,
            deal.rawTitle,
            deal.rawText
        ).joinToString(" ")
        return womensOrKidsHit(text) != null
    }

    /**
     * Returns a concise reason string if the deal should be hidden as noise, or null if it should stay visible.
     */
    fun exclusionReason(
        deal: RawDealInput,
        enrichment: ExtractedProduct?,
        evaluation: DealEvaluation,
        preferences: UserPreferences,
        matchedWishlistItem: WishlistItem? = null
    ): String? {
        val text = listOfNotNull(
            enrichment?.title,
            enrichment?.brand,
            enrichment?.category,
            deal.rawTitle,
            deal.rawText
        ).joinToString(" ")

        if (isExcludedByWomensOrKids(deal, enrichment, preferences, matchedWishlistItem)) {
            val hit = womensOrKidsHit(text) ?: "women/kids"
            return "Filtered: women/kids ($hit)"
        }

        // Active wishlist matches still bypass the general category allowlist (e.g. a requested Smart TV).
        if (evaluation.verdict.isRelevant) return null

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
