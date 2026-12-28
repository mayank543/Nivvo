package com.example.scout.domain.filtering

import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.UserPreferences
import com.example.scout.domain.model.WishlistItem
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
import com.example.scout.domain.taxonomy.ProductTaxonomy
import com.example.scout.domain.taxonomy.TaxonomyNode

/**
 * Personal-relevance policy backed by the hierarchical [ProductTaxonomy] instead of flat
 * monolithic regexes.
 *
 * Allowed by default:
 * - Fashion > Men's Fashion / Unisex (Clothing, Footwear, Accessories)
 * - Personal Care (Skincare & Dermatology, Haircare, Grooming, Body Care, Fragrances)
 *
 * Filtered when enabled:
 * - Fashion > Women's Fashion, Kids' Fashion, and Beauty (Makeup)
 * - Electronics, Home Appliances, Groceries, and Uncategorized promos
 *
 * Active wishlist matches bypass the general category allowlist, while women's/kids' filtering
 * is only bypassed if the matched wishlist item itself asks for women's/kids' products.
 */
object NoiseFilterPolicy {

    /**
     * Returns a concise label if [text] classifies into Women's Fashion, Kids' Fashion, or Beauty,
     * or null otherwise. Reused by [com.example.scout.domain.extraction.PlatformSaleDetector].
     */
    fun womensOrKidsHit(text: String): String? {
        val node = ProductTaxonomy.classify(text)
        return if (isWomensOrKidsNode(node)) {
            node.subcategory.ifBlank { node.group.ifBlank { node.genderHint.label } }
        } else {
            null
        }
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
        if (matchedWishlistItem != null) {
            val wishNode = ProductTaxonomy.classify("${matchedWishlistItem.title} ${matchedWishlistItem.category}")
            if (isWomensOrKidsNode(wishNode)) return false
        }
        val node = ProductTaxonomy.classify(combinedText(deal, enrichment))
        return isWomensOrKidsNode(node)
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
        val node = ProductTaxonomy.classify(combinedText(deal, enrichment))

        if (isExcludedByWomensOrKids(deal, enrichment, preferences, matchedWishlistItem)) {
            return "Filtered: ${node.path.ifBlank { "women/kids" }}"
        }

        // Active wishlist matches still bypass the general category allowlist (e.g. a requested Smart TV).
        if (evaluation.verdict.isRelevant) return null

        if (preferences.hideUnrelatedCategories && !node.isAllowedByDefault) {
            val label = if (node.domain == ProductDomain.UNKNOWN) {
                "outside men's fashion & personal care"
            } else {
                node.path
            }
            return "Filtered: $label"
        }

        return null
    }

    private fun isWomensOrKidsNode(node: TaxonomyNode): Boolean =
        node.domain == ProductDomain.BEAUTY ||
            node.genderHint == DealGender.WOMEN ||
            node.genderHint == DealGender.KIDS

    private fun combinedText(deal: RawDealInput, enrichment: ExtractedProduct?): String =
        listOfNotNull(
            enrichment?.title,
            enrichment?.brand,
            enrichment?.category,
            deal.rawTitle,
            deal.rawText
        ).joinToString(" ")
}
