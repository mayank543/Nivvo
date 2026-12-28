package com.example.scout.domain.learning

import com.example.scout.domain.extraction.SimpleJsonParser
import kotlin.math.pow

/**
 * Rebuilt deterministically from the append-only [PreferenceEvent] log (plus optional
 * user-deleted keys stored in preferences). Never modifies code — only produces numeric weights.
 */
data class PreferenceProfile(
    val brandWeights: Map<String, Double> = emptyMap(),
    val categoryWeights: Map<String, Double> = emptyMap(),
    val priceBandWeights: Map<String, Double> = emptyMap(),
    val discountBandWeights: Map<String, Double> = emptyMap(),
    val genderWeights: Map<String, Double> = emptyMap(),
    val retailerWeights: Map<String, Double> = emptyMap(),
    val totalEventsProcessed: Int = 0
) {
    /**
     * Compact, privacy-safe preference summary intended for future LLM context (never full history).
     */
    fun toCompactSummary(maxPerGroup: Int = 5): String {
        val likedBrands = topEntries(brandWeights, positive = true, maxPerGroup)
        val dislikedBrands = topEntries(brandWeights, positive = false, maxPerGroup)
        val likedCats = topEntries(categoryWeights, positive = true, maxPerGroup)
        val priceBands = topEntries(priceBandWeights, positive = true, 3)

        return buildList {
            if (likedBrands.isNotEmpty()) add("Liked brands: ${likedBrands.joinToString(", ")}")
            if (dislikedBrands.isNotEmpty()) add("Avoided brands: ${dislikedBrands.joinToString(", ")}")
            if (likedCats.isNotEmpty()) add("Liked categories: ${likedCats.joinToString(", ")}")
            if (priceBands.isNotEmpty()) add("Preferred price bands: ${priceBands.joinToString(", ")}")
        }.joinToString(" | ").ifEmpty { "No strong learned tastes yet." }
    }

    private fun topEntries(map: Map<String, Double>, positive: Boolean, limit: Int): List<String> =
        map.entries
            .filter { if (positive) it.value >= 0.25 else it.value <= -0.25 }
            .sortedByDescending { if (positive) it.value else -it.value }
            .take(limit)
            .map { it.key }
}

object PreferenceProfileBuilder {

    /** Lasting taste (e.g. liked brands/styles) decays slowly. */
    const val TASTE_HALF_LIFE_DAYS: Double = 120.0

    /** One-time purchase needs (e.g. bought/saved/archived item) fade much faster. */
    const val ONE_TIME_HALF_LIFE_DAYS: Double = 14.0

    private const val MILLIS_PER_DAY: Double = 86_400_000.0

    fun rebuild(
        events: List<PreferenceEvent>,
        nowEpochMillis: Long,
        hiddenKeys: Set<String> = emptySet(),
        manualOverrides: Map<String, Double> = emptyMap()
    ): PreferenceProfile {
        val brands = mutableMapOf<String, Double>()
        val categories = mutableMapOf<String, Double>()
        val priceBands = mutableMapOf<String, Double>()
        val discountBands = mutableMapOf<String, Double>()
        val genders = mutableMapOf<String, Double>()
        val retailers = mutableMapOf<String, Double>()

        for (event in events) {
            val baseWeight = baseWeightFor(event.eventType)
            if (baseWeight == 0.0) continue

            val ageDays = ((nowEpochMillis - event.createdAtEpochMillis).coerceAtLeast(0L)) / MILLIS_PER_DAY
            val halfLife = if (event.intentScope == IntentScope.TASTE) {
                TASTE_HALF_LIFE_DAYS
            } else {
                ONE_TIME_HALF_LIFE_DAYS
            }
            val decay = 0.5.pow(ageDays / halfLife)
            val contribution = baseWeight * decay

            val meta = parseMetadata(event.metadataJson)
            meta["brand"]?.let { accumulate(brands, it, contribution, "brand:$it", hiddenKeys) }
            meta["category"]?.let { accumulate(categories, it, contribution, "category:$it", hiddenKeys) }
            meta["priceBand"]?.let { accumulate(priceBands, it, contribution, "priceBand:$it", hiddenKeys) }
            meta["discountBand"]?.let { accumulate(discountBands, it, contribution, "discountBand:$it", hiddenKeys) }
            meta["gender"]?.let { accumulate(genders, it, contribution, "gender:$it", hiddenKeys) }
            meta["retailer"]?.let { accumulate(retailers, it, contribution * 0.5, "retailer:$it", hiddenKeys) }
        }

        // Apply explicit user weight edits last so manual control always wins.
        manualOverrides.forEach { (prefixedKey, value) ->
            when {
                prefixedKey.startsWith("brand:") -> brands[prefixedKey.removePrefix("brand:")] = value
                prefixedKey.startsWith("category:") -> categories[prefixedKey.removePrefix("category:")] = value
                prefixedKey.startsWith("priceBand:") -> priceBands[prefixedKey.removePrefix("priceBand:")] = value
                prefixedKey.startsWith("discountBand:") -> discountBands[prefixedKey.removePrefix("discountBand:")] = value
                prefixedKey.startsWith("gender:") -> genders[prefixedKey.removePrefix("gender:")] = value
                prefixedKey.startsWith("retailer:") -> retailers[prefixedKey.removePrefix("retailer:")] = value
            }
        }

        return PreferenceProfile(
            brandWeights = normalizeClamp(brands),
            categoryWeights = normalizeClamp(categories),
            priceBandWeights = normalizeClamp(priceBands),
            discountBandWeights = normalizeClamp(discountBands),
            genderWeights = normalizeClamp(genders),
            retailerWeights = normalizeClamp(retailers),
            totalEventsProcessed = events.size
        )
    }

    /**
     * Explicit weight table keeping IGNORE intentionally weak (0.12x of THUMBS_DOWN).
     */
    fun baseWeightFor(type: PreferenceEventType): Double = when (type) {
        PreferenceEventType.THUMBS_UP -> 1.0
        PreferenceEventType.SAVE -> 0.9
        PreferenceEventType.PURCHASED -> 0.7
        PreferenceEventType.OPEN -> 0.45
        PreferenceEventType.RESTORE -> 0.2
        PreferenceEventType.ARCHIVE -> -0.2
        PreferenceEventType.UNSAVE -> -0.35
        PreferenceEventType.IGNORE -> -0.12
        PreferenceEventType.DISMISS -> -0.85
        PreferenceEventType.THUMBS_DOWN -> -1.0
    }

    fun parseMetadata(json: String): Map<String, String> {
        val parsed = runCatching { SimpleJsonParser.parse(json) }.getOrNull() as? Map<*, *>
            ?: return emptyMap()
        return parsed.entries
            .mapNotNull { (k, v) ->
                val key = k as? String ?: return@mapNotNull null
                val value = v?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                key to value
            }
            .toMap()
    }

    private fun accumulate(
        target: MutableMap<String, Double>,
        key: String,
        delta: Double,
        prefixedKey: String,
        hiddenKeys: Set<String>
    ) {
        if (prefixedKey in hiddenKeys) return
        target[key] = (target[key] ?: 0.0) + delta
    }

    private fun normalizeClamp(raw: Map<String, Double>): Map<String, Double> =
        raw.filterValues { kotlin.math.abs(it) >= 0.05 }
            .mapValues { (_, v) -> (v / 2.0).coerceIn(-1.0, 1.0) }
}
