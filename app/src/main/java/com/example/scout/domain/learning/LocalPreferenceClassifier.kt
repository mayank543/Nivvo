package com.example.scout.domain.learning

import com.example.scout.domain.extraction.SimpleJsonParser
import kotlin.math.exp

/**
 * Compact numeric feature vector fed into the small on-device logistic regression classifier.
 */
data class PreferenceFeatures(
    val brandWeight: Double,
    val categoryWeight: Double,
    val priceBandWeight: Double,
    val discountBandWeight: Double,
    val genderWeight: Double,
    val embeddingDelta: Double,
    val wishlistMatchScore: Double,
    val hasVerifiedPrice: Double
) {
    fun toDoubleArray(): DoubleArray = doubleArrayOf(
        brandWeight,
        categoryWeight,
        priceBandWeight,
        discountBandWeight,
        genderWeight,
        embeddingDelta,
        wishlistMatchScore,
        hasVerifiedPrice
    )

    companion object {
        const val FEATURE_COUNT = 8
    }
}

data class LabeledTrainingExample(
    val features: PreferenceFeatures,
    val label: Double, // 1.0 liked / saved / opened, 0.0 dismissed / disliked / ignored
    val sampleWeight: Double,
    val timestampEpochMillis: Long
)

data class ClassifierWeights(
    val weights: DoubleArray,
    val bias: Double,
    val validationScore: Double,
    val sampleCount: Int
) {
    fun predictProbability(features: PreferenceFeatures): Double {
        val x = features.toDoubleArray()
        var z = bias
        for (i in x.indices) {
            if (i < weights.size) z += weights[i] * x[i]
        }
        return sigmoid(z)
    }

    fun toJson(): String = buildString {
        append("{\"bias\":").append(bias)
        append(",\"val\":").append(validationScore)
        append(",\"n\":").append(sampleCount)
        append(",\"w\":[")
        weights.forEachIndexed { idx, v ->
            if (idx > 0) append(',')
            append(v)
        }
        append("]}")
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ClassifierWeights) return false
        return bias == other.bias &&
            validationScore == other.validationScore &&
            sampleCount == other.sampleCount &&
            weights.contentEquals(other.weights)
    }

    override fun hashCode(): Int {
        var result = weights.contentHashCode()
        result = 31 * result + bias.hashCode()
        result = 31 * result + validationScore.hashCode()
        result = 31 * result + sampleCount
        return result
    }

    companion object {
        fun fromJson(json: String): ClassifierWeights? {
            val map = runCatching { SimpleJsonParser.parse(json) }.getOrNull() as? Map<*, *>
                ?: return null
            val bias = (map["bias"] as? Number)?.toDouble() ?: return null
            val valScore = (map["val"] as? Number)?.toDouble() ?: 0.0
            val n = (map["n"] as? Number)?.toInt() ?: 0
            val rawW = map["w"] as? List<*> ?: return null
            val weights = rawW.mapNotNull { (it as? Number)?.toDouble() }.toDoubleArray()
            if (weights.size != PreferenceFeatures.FEATURE_COUNT) return null
            return ClassifierWeights(weights, bias, valScore, n)
        }

        private fun sigmoid(z: Double): Double {
            val clamped = z.coerceIn(-20.0, 20.0)
            return 1.0 / (1.0 + exp(-clamped))
        }
    }
}

/**
 * Pure Kotlin L2-regularized logistic regression trained via deterministic SGD.
 *
 * Gating rule: a newly trained candidate model is promoted ONLY if its chronological holdout
 * accuracy meets or beats the currently active model's validation score.
 */
object LocalPreferenceClassifier {

    const val MIN_TRAINING_EXAMPLES = 12

    fun trainAndGate(
        examples: List<LabeledTrainingExample>,
        currentActive: ClassifierWeights?,
        learningRate: Double = 0.08,
        l2Lambda: Double = 0.02,
        epochs: Int = 25
    ): Pair<ClassifierWeights?, Boolean> {
        if (examples.size < MIN_TRAINING_EXAMPLES) return currentActive to false

        val sorted = examples.sortedBy { it.timestampEpochMillis }
        val splitIndex = ((sorted.size * 0.8).toInt()).coerceIn(6, sorted.size - 2)
        val trainSet = sorted.subList(0, splitIndex)
        val valSet = sorted.subList(splitIndex, sorted.size)

        val w = DoubleArray(PreferenceFeatures.FEATURE_COUNT)
        var b = 0.0

        repeat(epochs) {
            for (example in trainSet) {
                val x = example.features.toDoubleArray()
                var z = b
                for (i in x.indices) z += w[i] * x[i]
                val pred = 1.0 / (1.0 + exp(-z.coerceIn(-20.0, 20.0)))
                val error = (pred - example.label) * example.sampleWeight
                for (i in w.indices) {
                    w[i] -= learningRate * (error * x[i] + l2Lambda * w[i])
                }
                b -= learningRate * error
            }
        }

        val candidate = ClassifierWeights(
            weights = w,
            bias = b,
            validationScore = 0.0,
            sampleCount = sorted.size
        )
        val candidateValScore = evaluateAccuracy(candidate, valSet)
        val scoredCandidate = candidate.copy(validationScore = candidateValScore)

        val shouldPromote = if (currentActive == null) {
            candidateValScore >= 0.5
        } else {
            val activeValScore = evaluateAccuracy(currentActive, valSet)
            candidateValScore >= activeValScore
        }

        return if (shouldPromote) scoredCandidate to true else scoredCandidate to false
    }

    fun evaluateAccuracy(model: ClassifierWeights, dataset: List<LabeledTrainingExample>): Double {
        if (dataset.isEmpty()) return 0.0
        var totalWeight = 0.0
        var correctWeight = 0.0
        for (ex in dataset) {
            val predictedLabel = if (model.predictProbability(ex.features) >= 0.5) 1.0 else 0.0
            totalWeight += ex.sampleWeight
            if (predictedLabel == ex.label) {
                correctWeight += ex.sampleWeight
            }
        }
        return if (totalWeight <= 0.0) 0.0 else correctWeight / totalWeight
    }
}
