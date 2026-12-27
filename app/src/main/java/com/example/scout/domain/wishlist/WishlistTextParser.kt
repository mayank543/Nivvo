package com.example.scout.domain.wishlist

import com.example.scout.domain.validation.WishlistValidator

/**
 * Structured hints parsed deterministically from spoken or typed natural language.
 * Users always review and can edit these fields before saving.
 */
data class ParsedWishlistDraft(
    val title: String,
    val preferredBrands: List<String> = emptyList(),
    val preferredColors: List<String> = emptyList(),
    val sizes: List<String> = emptyList(),
    val materials: List<String> = emptyList(),
    val minBudgetInr: Int? = null,
    val maxBudgetInr: Int? = null,
    val minDiscountPercent: Int? = null
)

object WishlistTextParser {

    private val LEAD_IN_REGEX = Regex(
        pattern = """^\s*(?:i\s+want|i\s+need|i\s+am\s+looking\s+for|i'm\s+looking\s+for|looking\s+for|find\s+me|search\s+for|buy|get\s+me)\s+(?:a|an|some|the)?\s*""",
        option = RegexOption.IGNORE_CASE
    )

    private val BETWEEN_BUDGET_REGEX = Regex(
        pattern = """\bbetween\s+(?:₹|rs\.?\s?|inr\s?)?(\d{2,7})\s+(?:and|to|-)\s+(?:₹|rs\.?\s?|inr\s?)?(\d{2,7})\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val MAX_BUDGET_REGEX = Regex(
        pattern = """\b(?:under|below|max|maximum|upto|up\s+to|within)\s+(?:₹|rs\.?\s?|inr\s?)?(\d{2,7})\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val MIN_DISCOUNT_REGEX = Regex(
        pattern = """\b(?:at\s+least|min(?:imum)?|above)?\s*(\d{1,2})\s*%\s*(?:off|discount)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val SIZE_REGEX = Regex(
        pattern = """\bsize\s+(xs|s|m|l|xl|xxl|2xl|3xl|\d{1,2})\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val KNOWN_BRANDS = listOf(
        "Nike", "Adidas", "Puma", "Reebok", "Decathlon", "Kalenji", "Quechua", "Domyos",
        "Asics", "New Balance", "Skechers", "Under Armour", "HRX", "Roadster", "Levi's",
        "Zara", "H&M", "Uniqlo", "U.S. Polo Assn.", "Tommy Hilfiger", "Allen Solly",
        "Peter England", "Milton", "Cello", "Borosil", "Sony", "JBL", "boAt", "Noise",
        "Samsung", "Apple", "OnePlus"
    )

    private val KNOWN_COLORS = listOf(
        "Black", "White", "Grey", "Gray", "Navy", "Blue", "Red", "Green", "Olive",
        "Beige", "Brown", "Maroon", "Yellow", "Orange", "Purple", "Pink", "Khaki"
    )

    private val KNOWN_MATERIALS = listOf(
        "Cotton", "Polyester", "Fleece", "Linen", "Denim", "Wool", "Nylon", "Leather",
        "Stainless steel", "Steel", "Glass", "Silicone"
    )

    fun parse(rawInput: String): ParsedWishlistDraft {
        val cleaned = rawInput.trim().replace(Regex("""\s+"""), " ")
        if (cleaned.isEmpty()) return ParsedWishlistDraft(title = "")

        val betweenMatch = BETWEEN_BUDGET_REGEX.find(cleaned)
        val minBudget = betweenMatch?.groupValues?.get(1)?.toIntOrNull()
        val maxBudget = betweenMatch?.groupValues?.get(2)?.toIntOrNull()
            ?: MAX_BUDGET_REGEX.find(cleaned)?.groupValues?.get(1)?.toIntOrNull()

        val discount = MIN_DISCOUNT_REGEX.find(cleaned)
            ?.groupValues?.get(1)
            ?.toIntOrNull()
            ?.takeIf { it in 1..95 }

        val brands = KNOWN_BRANDS.filter { containsWord(cleaned, it) }
        val colors = KNOWN_COLORS.filter { containsWord(cleaned, it) }
        val materials = KNOWN_MATERIALS.filter { containsWord(cleaned, it) }
        val sizes = SIZE_REGEX.findAll(cleaned)
            .map { it.groupValues[1].uppercase() }
            .distinct()
            .toList()

        // Build a concise product title while preserving core item words (including garment type).
        val title = cleaned
            .replace(LEAD_IN_REGEX, "")
            .replace(BETWEEN_BUDGET_REGEX, "")
            .replace(MAX_BUDGET_REGEX, "")
            .replace(MIN_DISCOUNT_REGEX, "")
            .replace(SIZE_REGEX, "")
            .replace(Regex("""\b(?:preferably|with|in|of)\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim(',', ' ', '.')
            .replaceFirstChar { it.uppercase() }
            .ifEmpty { cleaned }

        return ParsedWishlistDraft(
            title = title,
            preferredBrands = WishlistValidator.parseTerms(brands.joinToString(",")),
            preferredColors = WishlistValidator.parseTerms(colors.joinToString(",")),
            sizes = sizes,
            materials = materials,
            minBudgetInr = minBudget,
            maxBudgetInr = maxBudget,
            minDiscountPercent = discount
        )
    }

    private fun containsWord(text: String, term: String): Boolean {
        val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(term)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
        return pattern.containsMatchIn(text)
    }
}
