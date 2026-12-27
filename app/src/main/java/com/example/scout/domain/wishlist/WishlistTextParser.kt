package com.example.scout.domain.wishlist

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.RequirementStrictness
import com.example.scout.domain.model.WishlistPriority
import com.example.scout.domain.validation.WishlistValidator

/**
 * Structured hints parsed deterministically from spoken or typed natural language.
 * Users always review and can edit every field before saving.
 */
data class ParsedWishlistDraft(
    val title: String? = null,
    val category: String? = null,
    val preferredBrands: List<String> = emptyList(),
    val excludedBrands: List<String> = emptyList(),
    val preferredColors: List<String> = emptyList(),
    val sizes: List<String> = emptyList(),
    val materials: List<String> = emptyList(),
    val attributes: List<String> = emptyList(),
    val minBudgetInr: Int? = null,
    val maxBudgetInr: Int? = null,
    val minDiscountPercent: Int? = null,
    val acceptableSubstitutions: String? = null,
    val productUrl: String? = null,
    val priority: WishlistPriority? = null,
    val strictness: RequirementStrictness = RequirementStrictness(),
    val filledFieldLabels: List<String> = emptyList()
)

object WishlistTextParser {

    private val LEAD_IN_REGEX = Regex(
        pattern = """^\s*(?:i\s+want|i\s+need|i\s+am\s+looking\s+for|i'm\s+looking\s+for|looking\s+for|find\s+me|search\s+for|buy|get\s+me|please\s+add|add)\s+(?:a|an|some|the)?\s*""",
        option = RegexOption.IGNORE_CASE
    )

    private val BETWEEN_BUDGET_REGEX = Regex(
        pattern = """\b(?:(?:price|budget)\s+(?:should\s+be|is|range)?\s*)?(?:between|from)\s+(?:₹|rs\.?\s?|inr\s?)?(\d{2,7})\s+(?:and|to|-)\s+(?:₹|rs\.?\s?|inr\s?)?(\d{2,7})(?:\s*(?:rupees?|rs\.?|inr))?\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val MAX_BUDGET_REGEX = Regex(
        pattern = """\b(?:the\s+)?(?:max(?:imum)?\s*(?:price|budget)?|price\s*(?:limit|cap)?|budget|under|below|up\s*to|upto|within|at\s+most|not\s+more\s+than|less\s+than)\s*(?:should\s+be|must\s+be|can\s+be|is|of|:|=)?\s*(?:under|below|less\s+than|at\s+most)?\s*(?:₹|rs\.?\s?|inr\s?)?(\d{2,7})(?:\s*(?:rupees?|rs\.?|inr))?\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val MIN_BUDGET_REGEX = Regex(
        pattern = """\b(?:the\s+)?(?:min(?:imum)?\s*(?:price|budget)|starting\s+(?:from|at)|above|more\s+than)\s*(?:should\s+be|must\s+be|is|of|:|=)?\s*(?:₹|rs\.?\s?|inr\s?)?(\d{2,7})(?:\s*(?:rupees?|rs\.?|inr))?\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val MIN_DISCOUNT_REGEX = Regex(
        pattern = """\b(?:(?:the\s+)?(?:min(?:imum)?\s*)?discount\s*(?:should\s+be|must\s+be|is|of|:)?\s*)?(?:at\s+least|min(?:imum)?|above)?\s*(\d{1,2})\s*%\s*(?:off|discount)?\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val PRIORITY_HIGH_REGEX = Regex(
        pattern = """\b(?:high\s+priority|priority\s+(?:should\s+be\s+|is\s+)?high|urgent(?:ly)?|asap)\b""",
        option = RegexOption.IGNORE_CASE
    )
    private val PRIORITY_MEDIUM_REGEX = Regex(
        pattern = """\b(?:medium\s+priority|normal\s+priority|priority\s+(?:should\s+be\s+|is\s+)?(?:medium|normal))\b""",
        option = RegexOption.IGNORE_CASE
    )
    private val PRIORITY_LOW_REGEX = Regex(
        pattern = """\b(?:low\s+priority|priority\s+(?:should\s+be\s+|is\s+)?low|not\s+urgent)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val EXCLUDED_CLAUSE_REGEX = Regex(
        pattern = """\b(?:exclude|excluding|avoid|except|don't\s+want|do\s+not\s+want|not\s+brand|no)\s+([a-zA-Z0-9&.'-]+(?:\s+(?:or|and)\s+[a-zA-Z0-9&.'-]+)*)""",
        option = RegexOption.IGNORE_CASE
    )

    private val SUBSTITUTION_CLAUSE_REGEX = Regex(
        pattern = """\b(?:open\s+to|acceptable\s+substitut(?:e|ions?)(?:\s+is|\s+are|:)?|or\s+similar(?:\s+like)?|alternatives?(?:\s+is|\s+are|:)?)\s+([^,.;]+)""",
        option = RegexOption.IGNORE_CASE
    )

    private val EXPLICIT_CATEGORY_REGEX = Regex(
        pattern = """\bcategory\s*(?:should\s+be|is|:)?\s*([a-zA-Z]+(?:\s+[a-zA-Z]+)?)""",
        option = RegexOption.IGNORE_CASE
    )

    private val SIZE_EXPLICIT_REGEX = Regex(
        pattern = """\bsize\s*(?:should\s+be|is|:)?\s*(extra\s+small|extra\s+large|double\s+xl|xs|s|m|l|xl|xxl|2xl|3xl|small|medium|large|\d{1,2})\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val CAPACITY_REGEX = Regex(
        pattern = """\b(\d{2,4}\s*(?:to|-)\s*\d{2,4}\s*(?:ml|l|litre|liter|litres|liters)|\d{1,4}\s*(?:ml|litre|liter|litres|liters))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val STRICT_BUDGET_REGEX = Regex(
        pattern = """\b(?:strict(?:ly)?\s+(?:budget|under|below|max)|hard\s+limit|budget\s+(?:is\s+)?required|must\s+be\s+(?:under|below)|cannot\s+exceed|max(?:imum)?\s+price\s+must\s+be)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val STRICT_BRAND_REGEX = Regex(
        pattern = """\b(?:brand\s+(?:is\s+)?required|strictly\s+brand|only\s+(?:from\s+)?(?:nike|adidas|puma|reebok|decathlon|kalenji|quechua|asics|skechers|hrx|roadster|uniqlo|zara)|must\s+be\s+(?:nike|adidas|puma|reebok|decathlon|kalenji|quechua|asics|skechers|hrx|roadster|uniqlo|zara))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val STRICT_COLOR_REGEX = Regex(
        pattern = """\b(?:color\s+(?:is\s+)?required|colour\s+(?:is\s+)?required|only\s+(?:in\s+)?(?:black|white|grey|gray|navy|blue|red|green|olive|beige|brown|maroon|yellow|orange|purple|pink|khaki)|must\s+be\s+(?:black|white|grey|gray|navy|blue|red|green|olive|beige|brown|maroon|yellow|orange|purple|pink|khaki))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val STRICT_MATERIAL_REGEX = Regex(
        pattern = """\b(?:material\s+(?:is\s+)?required|only\s+(?:cotton|polyester|fleece|linen|denim|wool|nylon|leather|stainless\s+steel|steel|glass)|must\s+be\s+(?:cotton|polyester|fleece|linen|denim|wool|nylon|leather|stainless\s+steel|steel|glass))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val STRICT_SIZE_REGEX = Regex(
        pattern = """\b(?:size\s+(?:is\s+)?required|strictly\s+size|only\s+size|must\s+be\s+size)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val KNOWN_BRANDS = listOf(
        "Nike", "Adidas", "Puma", "Reebok", "Decathlon", "Kalenji", "Quechua", "Domyos",
        "Asics", "New Balance", "Skechers", "Under Armour", "HRX", "Roadster", "Levi's",
        "Zara", "H&M", "Uniqlo", "U.S. Polo Assn.", "Tommy Hilfiger", "Allen Solly",
        "Peter England", "Milton", "Cello", "Borosil", "Sony", "JBL", "boAt", "Noise",
        "Samsung", "Apple", "OnePlus", "Generic"
    )

    private val KNOWN_COLORS = listOf(
        "Black", "White", "Grey", "Gray", "Navy", "Blue", "Red", "Green", "Olive",
        "Beige", "Brown", "Maroon", "Yellow", "Orange", "Purple", "Pink", "Khaki",
        "Charcoal", "Teal", "Cream"
    )

    private val KNOWN_MATERIALS = listOf(
        "Stainless steel", "Cotton", "Polyester", "Fleece", "Linen", "Denim", "Wool",
        "Nylon", "Leather", "Steel", "Glass", "Silicone", "Dri-fit", "Dry fit"
    )

    private val KNOWN_ATTRIBUTES = listOf(
        "zipper pocket", "zip pocket", "waterproof", "lightweight", "breathable",
        "quick dry", "oversized", "regular fit", "slim fit", "relaxed fit",
        "insulated", "leak proof", "full sleeve", "half sleeve", "sleeveless",
        "hooded", "wireless", "noise cancelling", "pockets"
    )

    private val SPOKEN_SIZE_WORDS = listOf(
        "extra small" to "XS",
        "extra large" to "XL",
        "double xl" to "XXL",
        "small" to "S",
        "medium" to "M",
        "large" to "L",
        "xxl" to "XXL",
        "2xl" to "2XL",
        "3xl" to "3XL",
        "xl" to "XL",
        "xs" to "XS"
    )

    private val NON_BRAND_EXCLUSIONS = setOf(
        "other", "others", "more", "than", "less", "price", "budget", "color", "colour",
        "size", "cheap", "expensive", "fake", "local", "bad", "old", "big", "small",
        "black", "white", "red", "blue", "grey", "gray", "cotton", "polyester", "urgent"
    )

    private val UNIT_WORDS = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19
    )

    private val TENS_WORDS = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90
    )

    private val SHORTHAND_K_REGEX = Regex("""\b(\d+(?:\.\d+)?)\s*k\b""", RegexOption.IGNORE_CASE)
    private val PERCENT_WORD_REGEX = Regex("""\bper\s*cent\b""", RegexOption.IGNORE_CASE)
    private val COMMA_NUMBER_REGEX = Regex("""(\d),(\d{3})""")

    fun parse(rawInput: String): ParsedWishlistDraft {
        val original = rawInput.trim().replace(Regex("""\s+"""), " ")
        if (original.isEmpty()) return ParsedWishlistDraft()

        // 1. Extract URL before normalizing text.
        val urlInfo = DealFingerprinter.extractFirstUrl(original)
        val withoutUrl = if (urlInfo != null) original.replace(urlInfo.rawUrl, " ") else original

        // 2. Normalize spoken numbers, "percent", "2k", and comma-formatted integers.
        val normalized = normalizeSpokenText(withoutUrl)

        // 3. Priority.
        val priority = when {
            PRIORITY_HIGH_REGEX.containsMatchIn(normalized) -> WishlistPriority.HIGH
            PRIORITY_LOW_REGEX.containsMatchIn(normalized) -> WishlistPriority.LOW
            PRIORITY_MEDIUM_REGEX.containsMatchIn(normalized) -> WishlistPriority.MEDIUM
            else -> null
        }

        // 4. Discount target (must be checked before stripping numbers/min budget).
        val discountMatch = MIN_DISCOUNT_REGEX.find(normalized)
        val minDiscount = discountMatch?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..95 }

        // 5. Budget range (min / max INR).
        val textWithoutDiscount = if (discountMatch != null) {
            normalized.removeRange(discountMatch.range)
        } else {
            normalized
        }
        val betweenMatch = BETWEEN_BUDGET_REGEX.find(textWithoutDiscount)
        val maxMatch = if (betweenMatch == null) MAX_BUDGET_REGEX.find(textWithoutDiscount) else null
        val minMatch = if (betweenMatch == null) MIN_BUDGET_REGEX.find(textWithoutDiscount) else null

        val minBudget = betweenMatch?.groupValues?.get(1)?.toIntOrNull()
            ?: minMatch?.groupValues?.get(1)?.toIntOrNull()
        val maxBudget = betweenMatch?.groupValues?.get(2)?.toIntOrNull()
            ?: maxMatch?.groupValues?.get(1)?.toIntOrNull()

        // 6. Substitutions clause.
        val substitutionMatch = SUBSTITUTION_CLAUSE_REGEX.find(textWithoutDiscount)
        val substitutions = substitutionMatch?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

        // 7. Excluded brands (extract before preferred brands so excluded ones never leak into preferred).
        val excludedBrands = mutableListOf<String>()
        val excludedRanges = mutableListOf<IntRange>()
        EXCLUDED_CLAUSE_REGEX.findAll(textWithoutDiscount).forEach { match ->
            val clause = match.groupValues[1]
            val parts = clause.split(Regex("""\s+(?:or|and)\s+|,""", RegexOption.IGNORE_CASE))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val validParts = parts.mapNotNull { part ->
                val known = KNOWN_BRANDS.firstOrNull { it.equals(part, ignoreCase = true) }
                when {
                    known != null -> known
                    part.lowercase() !in NON_BRAND_EXCLUSIONS && part.length in 2..24 ->
                        part.replaceFirstChar { it.uppercase() }
                    else -> null
                }
            }
            if (validParts.isNotEmpty()) {
                excludedBrands.addAll(validParts)
                excludedRanges.add(match.range)
            }
        }
        val excludedLower = excludedBrands.map { it.lowercase() }.toSet()
        val dedupExcluded = WishlistValidator.parseTerms(excludedBrands.joinToString(","))

        // 8. Preferred brands (excluding excludedBrands and brands inside the substitution clause).
        val textForPreferred = removeText(
            removeRanges(textWithoutDiscount, excludedRanges),
            substitutionMatch?.value
        )
        val preferredBrands = WishlistValidator.parseTerms(
            KNOWN_BRANDS
                .filter { containsWord(textForPreferred, it) && it.lowercase() !in excludedLower }
                .joinToString(",")
        )

        // 9. Colors, materials, sizes, attributes.
        val colors = WishlistValidator.parseTerms(
            KNOWN_COLORS.filter { containsWord(textForPreferred, it) }.joinToString(",")
        )
        val materials = extractMaterials(textForPreferred)
        val sizes = extractSizes(textForPreferred)
        val attributes = extractAttributes(textForPreferred)

        // 10. Strictness flags.
        val strictness = RequirementStrictness(
            brandRequired = STRICT_BRAND_REGEX.containsMatchIn(normalized),
            colorRequired = STRICT_COLOR_REGEX.containsMatchIn(normalized),
            materialRequired = STRICT_MATERIAL_REGEX.containsMatchIn(normalized),
            sizeRequired = STRICT_SIZE_REGEX.containsMatchIn(normalized),
            budgetRequired = STRICT_BUDGET_REGEX.containsMatchIn(normalized)
        )

        // 11. Category (explicit or lightly inferred from product keywords).
        val explicitCategoryMatch = EXPLICIT_CATEGORY_REGEX.find(textForPreferred)
        val category = explicitCategoryMatch?.groupValues?.get(1)?.trim()
            ?.replaceFirstChar { it.uppercase() }
            ?: inferCategory(textForPreferred)

        // 12. Build clean title (strip spoken meta-clauses, keep actual item description).
        val title = buildCleanTitle(
            source = textWithoutDiscount,
            excludedRanges = excludedRanges,
            betweenMatch = betweenMatch,
            maxMatch = maxMatch,
            minMatch = minMatch,
            substitutionMatch = substitutionMatch,
            explicitCategoryMatch = explicitCategoryMatch
        )

        val filled = buildList {
            if (title != null) add("Product")
            if (category != null) add("Category")
            if (priority != null) add("Priority")
            if (preferredBrands.isNotEmpty()) add("Brands")
            if (dedupExcluded.isNotEmpty()) add("Excluded")
            if (colors.isNotEmpty()) add("Color")
            if (sizes.isNotEmpty()) add("Size")
            if (materials.isNotEmpty()) add("Material")
            if (attributes.isNotEmpty()) add("Attributes")
            if (minBudget != null) add("Min ₹")
            if (maxBudget != null) add("Max ₹")
            if (minDiscount != null) add("Discount %")
            if (substitutions != null) add("Notes")
            if (urlInfo != null) add("URL")
            if (strictness.brandRequired || strictness.colorRequired ||
                strictness.materialRequired || strictness.sizeRequired || strictness.budgetRequired
            ) {
                add("Strict flags")
            }
        }

        return ParsedWishlistDraft(
            title = title,
            category = category,
            preferredBrands = preferredBrands,
            excludedBrands = dedupExcluded,
            preferredColors = colors,
            sizes = sizes,
            materials = materials,
            attributes = attributes,
            minBudgetInr = minBudget,
            maxBudgetInr = maxBudget,
            minDiscountPercent = minDiscount,
            acceptableSubstitutions = substitutions,
            productUrl = urlInfo?.rawUrl,
            priority = priority,
            strictness = strictness,
            filledFieldLabels = filled
        )
    }

    internal fun normalizeSpokenText(input: String): String {
        var text = input.replace(PERCENT_WORD_REGEX, "%")
        while (COMMA_NUMBER_REGEX.containsMatchIn(text)) {
            text = COMMA_NUMBER_REGEX.replace(text, "$1$2")
        }
        text = SHORTHAND_K_REGEX.replace(text) { match ->
            val value = match.groupValues[1].toDoubleOrNull() ?: return@replace match.value
            (value * 1000).toInt().toString()
        }
        return replaceSpokenNumberWords(text)
            .replace(Regex("""(\d)\s+%"""), "$1%")
    }

    private fun replaceSpokenNumberWords(text: String): String {
        val tokens = text.split(Regex("""\s+"""))
        val out = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val precededByBetween = i > 0 && tokens[i - 1].equals("between", ignoreCase = true)
            val (parsedNumber, consumed) = tryReadNumberWords(tokens, i, allowAnd = !precededByBetween)
            if (parsedNumber != null && consumed > 0) {
                out.add(parsedNumber.toString())
                i += consumed
            } else {
                out.add(tokens[i])
                i++
            }
        }
        return out.joinToString(" ")
    }

    private fun tryReadNumberWords(
        tokens: List<String>,
        start: Int,
        allowAnd: Boolean
    ): Pair<Int?, Int> {
        var i = start
        var total = 0
        var current = 0
        var matchedAny = false

        while (i < tokens.size) {
            val raw = tokens[i]
            val clean = raw.lowercase().trim(',', '.', ';', ':')
            when {
                clean in UNIT_WORDS -> {
                    current += UNIT_WORDS.getValue(clean)
                    matchedAny = true
                    i++
                }
                clean in TENS_WORDS -> {
                    current += TENS_WORDS.getValue(clean)
                    matchedAny = true
                    i++
                }
                clean == "hundred" && matchedAny -> {
                    current = (if (current == 0) 1 else current) * 100
                    i++
                }
                clean == "thousand" && matchedAny -> {
                    total += (if (current == 0) 1 else current) * 1000
                    current = 0
                    i++
                }
                allowAnd && clean == "and" && matchedAny && i + 1 < tokens.size -> {
                    val nextClean = tokens[i + 1].lowercase().trim(',', '.', ';', ':')
                    if (nextClean in UNIT_WORDS || nextClean in TENS_WORDS) {
                        i++
                    } else {
                        break
                    }
                }
                else -> break
            }
            if (raw.endsWith(',') || raw.endsWith('.')) break
        }
        if (!matchedAny) return null to 0
        return (total + current) to (i - start)
    }

    private fun extractMaterials(text: String): List<String> {
        val found = mutableListOf<String>()
        for (material in KNOWN_MATERIALS) {
            if (material == "Steel" && found.any { it == "Stainless steel" }) continue
            if (containsWord(text, material)) found.add(material)
        }
        return WishlistValidator.parseTerms(found.joinToString(","))
    }

    private fun extractSizes(text: String): List<String> {
        val found = linkedSetOf<String>()
        SIZE_EXPLICIT_REGEX.findAll(text).forEach { match ->
            val raw = match.groupValues[1].lowercase().replace(Regex("""\s+"""), " ")
            val normalized = SPOKEN_SIZE_WORDS.firstOrNull { it.first == raw }?.second ?: raw.uppercase()
            found.add(normalized)
        }
        SPOKEN_SIZE_WORDS.forEach { (word, code) ->
            if (word.length >= 4 && containsWord(text, word)) {
                found.add(code)
            }
        }
        return found.toList()
    }

    private fun extractAttributes(text: String): List<String> {
        val found = mutableListOf<String>()
        CAPACITY_REGEX.findAll(text).forEach { match ->
            found.add(match.groupValues[1].trim())
        }
        KNOWN_ATTRIBUTES.forEach { attr ->
            if (attr == "pockets" && found.any { it.contains("pocket") }) return@forEach
            if (containsWord(text, attr)) found.add(attr)
        }
        return WishlistValidator.parseTerms(found.joinToString(","))
    }

    private fun inferCategory(text: String): String? {
        val lower = text.lowercase()
        return when {
            listOf("running", "gym", "workout", "training", "sports", "dri-fit", "activewear", "jogger", "trackpant", "track pant")
                .any { containsWord(lower, it) } -> "Activewear"
            listOf("shoe", "shoes", "sneaker", "sneakers", "trainer", "sandal", "slider", "slipper", "boot")
                .any { containsWord(lower, it) } -> "Footwear"
            listOf("t-shirt", "tshirt", "t shirt", "tee", "polo", "shirt", "sweatpant", "sweat pent", "trouser", "pant", "pants", "short", "shorts", "jacket", "hoodie", "sweatshirt", "jeans")
                .any { containsWord(lower, it) } -> "Apparel"
            listOf("water bottle", "bottle", "flask", "sipper", "backpack", "bag", "rucksack", "tumbler")
                .any { containsWord(lower, it) } -> "Everyday"
            listOf("earbuds", "earphone", "headphone", "headset", "smartwatch", "watch", "speaker", "laptop", "phone")
                .any { containsWord(lower, it) } -> "Electronics"
            else -> null
        }
    }

    private fun buildCleanTitle(
        source: String,
        excludedRanges: List<IntRange>,
        betweenMatch: MatchResult?,
        maxMatch: MatchResult?,
        minMatch: MatchResult?,
        substitutionMatch: MatchResult?,
        explicitCategoryMatch: MatchResult?
    ): String? {
        var cleaned = removeRanges(source, excludedRanges)
        listOfNotNull(betweenMatch, maxMatch, minMatch, substitutionMatch, explicitCategoryMatch)
            .forEach { match -> cleaned = cleaned.replace(match.value, " ") }

        cleaned = cleaned
            .replace(LEAD_IN_REGEX, "")
            .replace(PRIORITY_HIGH_REGEX, " ")
            .replace(PRIORITY_MEDIUM_REGEX, " ")
            .replace(PRIORITY_LOW_REGEX, " ")
            .replace(SIZE_EXPLICIT_REGEX, " ")
            .replace(STRICT_BUDGET_REGEX, " ")
            .replace(STRICT_BRAND_REGEX, " ")
            .replace(STRICT_COLOR_REGEX, " ")
            .replace(STRICT_MATERIAL_REGEX, " ")
            .replace(STRICT_SIZE_REGEX, " ")
            .replace(Regex("""\b(?:and|or)\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\s*(?:and|or|,)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[,;.]+\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(',', ' ', '.', ';', ':')

        return cleaned.takeIf { it.isNotEmpty() }?.replaceFirstChar { it.uppercase() }
    }

    private fun removeRanges(text: String, ranges: List<IntRange>): String {
        if (ranges.isEmpty()) return text
        var result = text
        ranges.sortedByDescending { it.first }.forEach { range ->
            result = result.removeRange(range)
        }
        return result
    }

    private fun removeText(text: String, snippet: String?): String =
        if (snippet != null) text.replace(snippet, " ") else text

    private fun containsWord(text: String, term: String): Boolean {
        val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(term)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
        return pattern.containsMatchIn(text)
    }
}
