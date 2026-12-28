package com.example.scout.data.ai

import com.example.scout.domain.learning.HashedTokenEmbeddingProvider
import com.example.scout.domain.learning.LocalEmbeddingProvider
import com.example.scout.domain.learning.VectorMath
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.embedding.Content
import com.google.mlkit.genai.embedding.EmbeddingGeneration
import com.google.mlkit.genai.embedding.EmbeddingModel
import com.google.mlkit.genai.embedding.EmbeddingRequest
import com.google.mlkit.genai.embedding.TaskConfig
import com.google.mlkit.genai.embedding.TextPart
import kotlinx.coroutines.CancellationException

/**
 * Optional on-device semantic embedding provider backed by ML Kit GenAI Embeddings (EmbeddingGemma)
 * via AICore, following the official handle-lifecycle, MRL dimension, and fallback guidelines.
 *
 * When AICore / EmbeddingGemma is unavailable, deprecated, or hits quota, callers fall back cleanly
 * to [HashedTokenEmbeddingProvider] so ranking always works offline on every device.
 *
 * Note: ML Kit GenAI API Additional Terms of Service apply to use of this API.
 */
class MlKitEmbeddingProvider(
    private val targetDimension: Int = HashedTokenEmbeddingProvider.DEFAULT_DIMENSION
) : LocalEmbeddingProvider {

    @Volatile
    private var activeModel: EmbeddingModel? = null

    @Volatile
    private var activeSignatureKey: String = FALLBACK_SIGNATURE

    override val modelSignature: String
        get() = activeSignatureKey

    override val dimension: Int
        get() = targetDimension

    suspend fun tryAcquire(): Boolean {
        if (activeModel != null) return true
        return try {
            val models = EmbeddingGeneration.getEmbeddingModels()
            val selected = PREFERRED_SIGNATURES.firstNotNullOfOrNull { target ->
                models.firstOrNull { target in it.getModelSignature() }
            } ?: models.firstOrNull()

            // Immediately close all unselected handles to avoid leaking AICore bindings.
            models.filter { it !== selected }.forEach { it.close() }
            if (selected == null) return false

            if (selected.isDeprecated()) {
                selected.close()
                return false
            }

            val status = selected.checkStatus()
            if (status != FeatureStatus.AVAILABLE) {
                selected.close()
                return false
            }

            selected.warmup()
            activeModel = selected
            val meta = selected.getMetadata()
            val supported = meta?.supportedOutputDimensions.orEmpty()
            val actualDim = targetDimension.takeIf { supported.size > 1 && it in supported }
                ?: supported.firstOrNull()
                ?: targetDimension
            activeSignatureKey = "${selected.getModelSignature()}:$actualDim"
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun embedText(text: String): FloatArray? {
        val model = activeModel ?: return null
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        val supported = runCatching { model.getMetadata()?.supportedOutputDimensions.orEmpty() }
            .getOrDefault(emptyList())
        val requestedDim = targetDimension.takeIf { supported.size > 1 && it in supported }

        var candidate = truncateSurrogateSafe(trimmed, maxChars = 900)
        repeat(4) {
            val request = EmbeddingRequest.Builder(Content(listOf(TextPart(candidate))))
                .setTaskConfig(TaskConfig.SemanticSimilarity())
                .setOutputDimension(requestedDim)
                .build()
            try {
                val result = model.generateEmbedding(request)
                val vector = result.embedding.vector
                activeSignatureKey = "${result.modelSignature}:${vector.size}"
                return VectorMath.normalize(vector)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: GenAiException) {
                when (e.errorCode) {
                    GenAiException.ErrorCode.REQUEST_TOO_LARGE -> {
                        if (candidate.length <= 32) return null
                        candidate = truncateSurrogateSafe(candidate, (candidate.length * 3) / 4)
                    }
                    GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED,
                    GenAiException.ErrorCode.BUSY,
                    GenAiException.ErrorCode.NOT_SUPPORTED -> return null
                    else -> return null
                }
            } catch (_: Throwable) {
                return null
            }
        }
        return null
    }

    fun close() {
        runCatching { activeModel?.close() }
        activeModel = null
    }

    private fun truncateSurrogateSafe(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        var end = maxChars.coerceAtLeast(0)
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) {
            end -= 1
        }
        return text.substring(0, end).trimEnd()
    }

    companion object {
        private val PREFERRED_SIGNATURES = listOf("embedding_gemma_v2", "embedding_gemma_v1")
        private const val FALLBACK_SIGNATURE = "hashed-ngram-v1-256"
    }
}
