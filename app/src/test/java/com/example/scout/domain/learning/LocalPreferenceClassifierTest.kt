package com.example.scout.domain.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPreferenceClassifierTest {

    private fun separableExample(index: Int, liked: Boolean): LabeledTrainingExample {
        val signal = if (liked) 0.9 else -0.9
        return LabeledTrainingExample(
            features = PreferenceFeatures(
                brandWeight = signal,
                categoryWeight = signal * 0.8,
                priceBandWeight = signal * 0.4,
                discountBandWeight = 0.2,
                genderWeight = 0.5,
                embeddingDelta = signal * 0.7,
                wishlistMatchScore = if (liked) 0.8 else 0.1,
                hasVerifiedPrice = 1.0
            ),
            label = if (liked) 1.0 else 0.0,
            sampleWeight = 1.0,
            timestampEpochMillis = 1_000L + index * 1_000L
        )
    }

    @Test
    fun skipsTrainingWhenFewerThanMinimumExamples() {
        val examples = (0 until LocalPreferenceClassifier.MIN_TRAINING_EXAMPLES - 1).map { i ->
            separableExample(i, liked = i % 2 == 0)
        }
        val (model, promoted) = LocalPreferenceClassifier.trainAndGate(examples, currentActive = null)
        assertFalse(promoted)
        assertEquals(null, model)
    }

    @Test
    fun trainsAndPromotesWhenSeparableAndRoundTripsJson() {
        val examples = (0 until 20).map { i ->
            separableExample(i, liked = i % 2 == 0)
        }
        val (candidate, promoted) = LocalPreferenceClassifier.trainAndGate(examples, currentActive = null)
        assertTrue(promoted)
        assertNotNull(candidate)
        val decoded = ClassifierWeights.fromJson(candidate!!.toJson())
        assertEquals(candidate, decoded)
    }

    @Test
    fun rejectsCandidateWhenActiveModelBeatsItOnHoldout() {
        val examples = (0 until 20).map { i ->
            separableExample(i, liked = i % 2 == 0)
        }
        // Construct an active model that gets 100% accuracy on the holdout set.
        val strongActive = ClassifierWeights(
            weights = doubleArrayOf(5.0, 5.0, 0.0, 0.0, 0.0, 5.0, 0.0, 0.0),
            bias = 0.0,
            validationScore = 1.0,
            sampleCount = 20
        )
        // Corrupt the training portion so the candidate learns opposite weights while holdout stays clean.
        val noisyExamples = examples.mapIndexed { idx, ex ->
            if (idx < 14) ex.copy(label = 1.0 - ex.label) else ex
        }
        val (_, promoted) = LocalPreferenceClassifier.trainAndGate(noisyExamples, currentActive = strongActive)
        assertFalse("Weak candidate must not replace stronger active model", promoted)
    }
}
