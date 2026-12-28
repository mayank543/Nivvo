package com.example.scout.data.ai

import com.example.scout.domain.learning.LlmBatchProvider
import com.example.scout.domain.learning.LlmProvider
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException

/**
 * On-device Gemini Nano provider via ML Kit GenAI Prompt API (`com.google.mlkit:genai-prompt:1.0.0`).
 *
 * Only runs when the model is already [FeatureStatus.AVAILABLE] on the device — never triggers
 * large background model downloads automatically.
 * Call [close] when done to release the AICore handle.
 */
class GeminiNanoProvider : LlmBatchProvider, AutoCloseable {

    override val provider: LlmProvider = LlmProvider.NANO
    override val modelName: String = "gemini-nano"

    private var client: GenerativeModel? = null

    override suspend fun isAvailable(): Boolean {
        return try {
            val model = client ?: Generation.getClient().also { client = it }
            model.checkStatus() == FeatureStatus.AVAILABLE
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun evaluateBatch(prompt: String): String? {
        val model = client ?: return null
        return try {
            val request = generateContentRequest(TextPart(prompt)) {
                temperature = 0.1f
                maxOutputTokens = 384
            }
            val response = model.generateContent(request)
            response.candidates.firstOrNull()?.text
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    override fun close() {
        runCatching { client?.close() }
        client = null
    }
}
