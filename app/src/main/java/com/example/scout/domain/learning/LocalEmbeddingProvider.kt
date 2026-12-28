package com.example.scout.domain.learning

import kotlin.math.sqrt

/**
 * Abstraction for generating fixed-dimension L2-normalized vectors locally on-device.
 * Implementations return null only when unavailable; [HashedTokenEmbeddingProvider] guarantees
 * offline fallback on every Android phone regardless of AICore support.
 */
interface LocalEmbeddingProvider {
    val modelSignature: String
    val dimension: Int
    suspend fun embedText(text: String): FloatArray?
}

object VectorMath {

    fun normalize(vector: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vector) sumSq += v * v
        val norm = sqrt(sumSq).toFloat()
        if (norm <= 1e-6f) return vector
        return FloatArray(vector.size) { vector[it] / norm }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        val len = minOf(a.size, b.size)
        if (len == 0) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until len) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom <= 1e-9) 0.0 else dot / denom
    }

    /**
     * Returns `(meanSimToPositive - meanSimToNegative)` in `[-1.0, 1.0]`, weighting higher
     * similarity more heavily via top-K average so multi-modal tastes (e.g. running shoes AND
     * office shirts) don't blur into one average vector.
     */
    fun tasteDelta(
        candidate: FloatArray,
        positiveVectors: List<FloatArray>,
        negativeVectors: List<FloatArray>,
        topK: Int = 3
    ): Double {
        if (positiveVectors.isEmpty() && negativeVectors.isEmpty()) return 0.0
        val posScore = if (positiveVectors.isEmpty()) 0.0 else {
            positiveVectors.map { cosineSimilarity(candidate, it).coerceAtLeast(0.0) }
                .sortedDescending()
                .take(topK)
                .average()
        }
        val negScore = if (negativeVectors.isEmpty()) 0.0 else {
            negativeVectors.map { cosineSimilarity(candidate, it).coerceAtLeast(0.0) }
                .sortedDescending()
                .take(topK)
                .average()
        }
        return (posScore - negScore).coerceIn(-1.0, 1.0)
    }
}

/**
 * Dependency-free, deterministic 256-dim signed feature-hashing embedding over unigrams and
 * bigrams. Runs identically on every Android device and in JVM unit tests.
 */
class HashedTokenEmbeddingProvider(
    override val dimension: Int = DEFAULT_DIMENSION
) : LocalEmbeddingProvider {

    override val modelSignature: String = "hashed-ngram-v1-$dimension"

    override suspend fun embedText(text: String): FloatArray {
        val vector = FloatArray(dimension)
        val tokens = text.lowercase()
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.length >= 2 && it !in STOP_WORDS }

        if (tokens.isEmpty()) return vector

        for (token in tokens) {
            addHashed(vector, token, weight = 1.0f)
        }
        for (i in 0 until tokens.size - 1) {
            addHashed(vector, "${tokens[i]}_${tokens[i + 1]}", weight = 0.7f)
        }
        return VectorMath.normalize(vector)
    }

    private fun addHashed(vector: FloatArray, token: String, weight: Float) {
        val h1 = fnv1a32(token)
        val bucket = (h1 and Int.MAX_VALUE) % dimension
        val sign = if ((h1 ushr 31) == 0) 1.0f else -1.0f
        vector[bucket] += sign * weight
    }

    private fun fnv1a32(input: String): Int {
        var hash = 0x811c9dc5.toInt()
        for (ch in input) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return hash
    }

    companion object {
        const val DEFAULT_DIMENSION = 256
        private val TOKEN_SPLIT_REGEX = Regex("""[^\p{L}\p{N}]+""")
        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "off", "flat", "upto", "sale", "deal", "loot",
            "mrp", "rs", "inr", "now", "buy", "link", "from", "this", "that", "new"
        )
    }
}
