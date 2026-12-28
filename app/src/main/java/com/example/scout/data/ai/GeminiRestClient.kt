package com.example.scout.data.ai

import com.example.scout.domain.extraction.SimpleJsonParser
import com.example.scout.domain.learning.LlmBatchProvider
import com.example.scout.domain.learning.LlmProvider
import com.example.scout.domain.model.UserPreferences
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Minimal opt-in Gemini REST client using [HttpURLConnection] (zero extra HTTP SDKs).
 *
 * Security rules:
 * - Reads the API key lazily from [SecretKeyStore] only when invoked.
 * - Sends the API key in the `x-goog-api-key` HTTP header, never in the URL query string.
 * - Never logs the key, raw prompts, or server error bodies.
 */
class GeminiRestClient(
    private val secretKeyStore: SecretKeyStore,
    override val modelName: String = UserPreferences.DEFAULT_GEMINI_MODEL
) : LlmBatchProvider {

    override val provider: LlmProvider = LlmProvider.GEMINI_REST

    private val safeModel: String
        get() = modelName.trim().takeIf { MODEL_NAME_REGEX.matches(it) }
            ?: UserPreferences.DEFAULT_GEMINI_MODEL

    override suspend fun isAvailable(): Boolean = secretKeyStore.hasKey()

    override suspend fun evaluateBatch(prompt: String): String? = withContext(Dispatchers.IO) {
        val apiKey = secretKeyStore.loadKey() ?: return@withContext null
        val endpoint = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent"
        )
        var connection: HttpURLConnection? = null
        try {
            connection = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey)
            }

            val body = buildRequestBody(prompt)
            connection.outputStream.use { out ->
                out.write(body.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext null
            }
            val rawResponse = BufferedReader(
                InputStreamReader(connection.inputStream, Charsets.UTF_8)
            ).use { it.readText() }

            extractCandidateText(rawResponse)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun buildRequestBody(prompt: String): String = buildString(prompt.length + 160) {
        append("{\"contents\":[{\"parts\":[{\"text\":")
        append(escapeJsonString(prompt))
        append("}]}],\"generationConfig\":{\"temperature\":0.1,\"maxOutputTokens\":512,")
        append("\"responseMimeType\":\"application/json\"}}")
    }

    private fun extractCandidateText(responseJson: String): String? {
        val root = runCatching { SimpleJsonParser.parse(responseJson) }.getOrNull() as? Map<*, *>
            ?: return null
        val candidates = root["candidates"] as? List<*> ?: return null
        val first = candidates.firstOrNull() as? Map<*, *> ?: return null
        val content = first["content"] as? Map<*, *> ?: return null
        val parts = content["parts"] as? List<*> ?: return null
        val firstPart = parts.firstOrNull() as? Map<*, *> ?: return null
        return (firstPart["text"] as? String)?.takeIf { it.isNotBlank() }
    }

    private fun escapeJsonString(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 20_000
        private val MODEL_NAME_REGEX = Regex("""^[A-Za-z0-9._-]+$""")
    }
}
