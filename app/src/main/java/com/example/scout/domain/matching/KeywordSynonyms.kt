package com.example.scout.domain.matching

import kotlin.math.abs

enum class TokenMatchKind(val scoreWeight: Double) {
    EXACT(1.0),
    SYNONYM(0.9),
    RELATED(0.75),
    FUZZY(0.8)
}

data class TokenMatch(
    val queryToken: String,
    val matchedToken: String,
    val kind: TokenMatchKind
)

/**
 * Offline, zero-cost clothing and shopping synonym expansion + typo-tolerant matcher.
 *
 * Groups keep distinct garment types separated (e.g. t-shirt never matches shorts),
 * while allowing synonyms (sweatpant <-> jogger <-> trackpant) and closely related
 * styles (t-shirt -> polo / henley / crewneck; sweatpant -> trouser / pant) with
 * transparent match explanations.
 */
object KeywordSynonyms {

    /**
     * Normalized direct synonym groups: every member means essentially the same product.
     */
    private val DIRECT_GROUPS: List<Set<String>> = listOf(
        setOf("tshirt", "tee", "tees", "tshirts"),
        setOf("sweatpant", "sweatpants", "jogger", "joggers", "trackpant", "trackpants", "lower", "lowers", "loungepant", "fleecepant", "pyjama", "pajama"),
        setOf("short", "shorts", "halfpant", "bermuda"),
        setOf("trouser", "trousers", "pant", "pants", "chino", "chinos", "slack", "slacks"),
        setOf("jean", "jeans", "denim"),
        setOf("jacket", "windcheater", "windbreaker", "outerwear"),
        setOf("hoodie", "hoody", "sweatshirt", "pullover"),
        setOf("shoe", "shoes", "sneaker", "sneakers", "trainer", "trainers", "footwear"),
        setOf("sandal", "sandals", "slider", "sliders", "slipper", "slippers", "flipflop", "flipflops"),
        setOf("bottle", "waterbottle", "flask", "sipper", "tumbler", "thermos"),
        setOf("bag", "backpack", "rucksack", "daypack", "knapsack"),
        setOf("duffel", "duffle", "gymbag"),
        setOf("earbud", "earbuds", "earphone", "earphones", "tws", "in-ear"),
        setOf("headphone", "headphones", "headset"),
        setOf("watch", "smartwatch", "fitnessband"),
        setOf("cap", "hat", "beanie"),
        setOf("sock", "socks"),
        setOf("jersey", "activewear")
    )

    /**
     * One-way broader/related style expansions:
     * e.g. asking for a "tshirt" also catches polo/henley/crewneck/oversized tops at slightly lower priority.
     */
    private val RELATED_MAP: Map<String, Set<String>> = mapOf(
        "tshirt" to setOf("polo", "henley", "crewneck", "roundneck", "vneck", "jersey", "top"),
        "tee" to setOf("polo", "henley", "crewneck", "roundneck", "vneck", "jersey", "top"),
        "sweatpant" to setOf("trouser", "pant", "cargo", "chino", "tracksuit"),
        "jogger" to setOf("trouser", "pant", "cargo", "chino", "tracksuit"),
        "trackpant" to setOf("trouser", "pant", "cargo", "tracksuit"),
        "pant" to setOf("trouser", "jogger", "sweatpant", "trackpant", "cargo", "chino", "jean", "lower"),
        "trouser" to setOf("pant", "jogger", "sweatpant", "trackpant", "cargo", "chino"),
        "shirt" to setOf("oxford", "flannel", "overshirt", "tshirt", "polo"),
        "jacket" to setOf("hoodie", "sweatshirt", "gilet", "parka", "coat", "fleece", "raincoat", "shell"),
        "hoodie" to setOf("jacket", "sweatshirt", "fleece", "pullover"),
        "sweatshirt" to setOf("hoodie", "jacket", "pullover", "fleece"),
        "short" to setOf("trunks", "boardshort", "gymshort", "runningshort"),
        "bottle" to setOf("mug", "canteen", "jug")
    )

    /**
     * Multi-word compounds that should also emit joined tokens (e.g. "t shirt" -> "tshirt").
     */
    private val COMPOUND_PREFIXES = setOf(
        "t", "sweat", "track", "water", "half", "gym", "running", "lounge", "fleece",
        "round", "v", "flip", "wind", "rain", "over", "smart", "fitness", "board", "cargo"
    )

    private val DIRECT_LOOKUP: Map<String, Set<String>> = buildMap {
        DIRECT_GROUPS.forEach { group ->
            group.forEach { term ->
                val existing = get(term).orEmpty()
                put(term, existing + (group - term))
            }
        }
    }

    /**
     * Expands a token list with joined adjacent compounds like "t shirt" -> "tshirt",
     * "sweat pent" -> "sweatpent", "water bottle" -> "waterbottle".
     */
    fun addCompounds(rawTokens: List<String>): Set<String> {
        val out = linkedSetOf<String>()
        rawTokens.forEach { out.add(it) }
        for (i in 0 until rawTokens.size - 1) {
            val first = rawTokens[i]
            val second = rawTokens[i + 1]
            if (first in COMPOUND_PREFIXES || (first == "t" && second.startsWith("shirt"))) {
                out.add(first + second)
            }
        }
        return out
    }

    /**
     * Finds the best match for a single wishlist query token inside the deal's tokens.
     * Preference order: EXACT > SYNONYM > FUZZY (typo) > RELATED (similar style).
     */
    fun matchToken(queryToken: String, dealTokens: Set<String>): TokenMatch? {
        if (queryToken in dealTokens) {
            return TokenMatch(queryToken, queryToken, TokenMatchKind.EXACT)
        }

        val synonyms = directSynonymsOf(queryToken)
        synonyms.firstOrNull { it in dealTokens }?.let { hit ->
            return TokenMatch(queryToken, hit, TokenMatchKind.SYNONYM)
        }

        // Check fuzzy match against exact query token or its canonical synonyms (catches "sweatpent" -> "sweatpant" -> "jogger").
        val fuzzyCandidate = findFuzzyMatch(queryToken, dealTokens)
        if (fuzzyCandidate != null) {
            return TokenMatch(queryToken, fuzzyCandidate, TokenMatchKind.FUZZY)
        }

        // Also check if the query token itself is a typo of a known dictionary word, then expand synonyms.
        val correctedQuery = findFuzzyDictionaryWord(queryToken)
        if (correctedQuery != null) {
            if (correctedQuery in dealTokens) {
                return TokenMatch(queryToken, correctedQuery, TokenMatchKind.FUZZY)
            }
            directSynonymsOf(correctedQuery).firstOrNull { it in dealTokens }?.let { hit ->
                return TokenMatch(queryToken, hit, TokenMatchKind.SYNONYM)
            }
            relatedTermsOf(correctedQuery).firstOrNull { it in dealTokens }?.let { hit ->
                return TokenMatch(queryToken, hit, TokenMatchKind.RELATED)
            }
        }

        // Broader / similar style match (e.g. t-shirt -> polo, sweatpant -> trouser).
        relatedTermsOf(queryToken).firstOrNull { it in dealTokens }?.let { hit ->
            return TokenMatch(queryToken, hit, TokenMatchKind.RELATED)
        }

        return null
    }

    /**
     * Returns true if [token] is a known garment/product noun or typo of one.
     * Useful when deciding whether a single-word or synonym match is meaningful.
     */
    fun isKnownCategoryTerm(token: String): Boolean =
        token in DIRECT_LOOKUP || token in RELATED_MAP

    private fun directSynonymsOf(token: String): Set<String> = DIRECT_LOOKUP[token].orEmpty()

    private fun relatedTermsOf(token: String): Set<String> {
        val result = linkedSetOf<String>()
        RELATED_MAP[token]?.let(result::addAll)
        directSynonymsOf(token).forEach { syn ->
            RELATED_MAP[syn]?.let(result::addAll)
        }
        return result
    }

    private val ALL_DICTIONARY_WORDS: Set<String> =
        (DIRECT_LOOKUP.keys + RELATED_MAP.keys).filter { it.length >= 4 }.toSet()

    private fun findFuzzyDictionaryWord(token: String): String? {
        if (token.length < 4 || isKnownCategoryTerm(token)) return null
        val maxDist = if (token.length >= 8) 2 else 1
        return ALL_DICTIONARY_WORDS.firstOrNull { candidate ->
            isWithinEditDistance(token, candidate, maxDist)
        }
    }

    private fun findFuzzyMatch(queryToken: String, dealTokens: Set<String>): String? {
        if (queryToken.length < 4) return null
        val maxDist = if (queryToken.length >= 8) 2 else 1
        return dealTokens.firstOrNull { dealToken ->
            dealToken.length >= 4 &&
                !(isKnownCategoryTerm(queryToken) && isKnownCategoryTerm(dealToken)) &&
                isWithinEditDistance(queryToken, dealToken, maxDist)
        }
    }

    internal fun isWithinEditDistance(a: String, b: String, maxDistance: Int): Boolean {
        if (abs(a.length - b.length) > maxDistance) return false
        if (a == b) return true
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > maxDistance) return false
            curr.copyInto(prev)
        }
        return prev[b.length] <= maxDistance
    }
}
