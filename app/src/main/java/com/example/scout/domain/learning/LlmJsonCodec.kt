package com.example.scout.domain.learning

import com.example.scout.domain.extraction.SimpleJsonParser

/**
 * Encodes compact batched prompts (using a short preference summary, never full history)
 * and strictly schema-validates LLM JSON responses.
 */
object LlmJsonCodec {

    private val CODE_FENCE_REGEX = Regex("""^```(?:json)?\s*|\s*```$""", RegexOption.IGNORE_CASE)

    fun buildBatchPrompt(
        preferenceSummary: String,
        items: List<SanitizedDealPayload>
    ): String {
        val summary = DealPayloadSanitizer.scrubText(preferenceSummary).take(400)
            .ifBlank { "No strong learned tastes yet." }
        val itemsJson = buildString {
            append('[')
            items.forEachIndexed { idx, item ->
                if (idx > 0) append(',')
                append('{')
                append("\"fp\":").append(jsonString(item.fingerprint))
                append(",\"title\":").append(jsonString(item.title))
                item.brand?.let { append(",\"brand\":").append(jsonString(it)) }
                item.category?.let { append(",\"category\":").append(jsonString(it)) }
                item.gender?.let { append(",\"gender\":").append(jsonString(it)) }
                item.retailer?.let { append(",\"retailer\":").append(jsonString(it)) }
                item.sellingPriceInr?.let { append(",\"price\":").append(it.toInt()) }
                item.mrpInr?.let { append(",\"mrp\":").append(it.toInt()) }
                item.discountPercent?.let { append(",\"disc\":").append(it) }
                if (item.materials.isNotEmpty()) {
                    append(",\"materials\":").append(jsonStringList(item.materials))
                }
                if (item.attributes.isNotEmpty()) {
                    append(",\"attrs\":").append(jsonStringList(item.attributes))
                }
                append('}')
            }
            append(']')
        }

        return """
            You rank shopping deals for one user.
            User preference summary: $summary
            Evaluate each item in JSON array below and respond ONLY with strict JSON matching:
            {"items":[{"fp":"<exact fp>","score":0-100,"confidence":0.0-1.0,"reason":"<=12 words","brand":"optional","category":"optional","gender":"Men's|Women's|Kids'|Unisex|null","tags":["up to 3 short style tags"]}]}
            Rules:
            - Do not invent missing prices or facts.
            - Use exact fp values from the input.
            - Keep reason concise and grounded in the preference summary or item attributes.
            Items: $itemsJson
        """.trimIndent()
    }

    /**
     * Parses and validates a batch JSON response against [allowedFingerprints].
     * Invalid entries are dropped rather than silently accepted. Returns empty list if the
     * outer JSON payload is malformed or missing the `items` array.
     */
    fun parseAndValidateBatchResponse(
        rawOutput: String,
        allowedFingerprints: Set<String>
    ): List<LlmBatchItemResult> {
        val cleaned = rawOutput.trim()
            .replace(CODE_FENCE_REGEX, "")
            .trim()
        val jsonSlice = extractJsonObject(cleaned) ?: return emptyList()
        val root = runCatching { SimpleJsonParser.parse(jsonSlice) }.getOrNull() as? Map<*, *>
            ?: return emptyList()
        val rawItems = root["items"] as? List<*> ?: return emptyList()

        val seen = mutableSetOf<String>()
        val validated = mutableListOf<LlmBatchItemResult>()

        for (entry in rawItems) {
            val map = entry as? Map<*, *> ?: continue
            val fp = (map["fp"] as? String)?.trim() ?: continue
            if (fp !in allowedFingerprints || !seen.add(fp)) continue

            val score = (map["score"] as? Number)?.toDouble() ?: continue
            val confidence = (map["confidence"] as? Number)?.toDouble() ?: continue
            if (score.isNaN() || confidence.isNaN()) continue
            if (score < 0.0 || score > 100.0) continue
            if (confidence < 0.0 || confidence > 1.0) continue

            val reason = (map["reason"] as? String)?.trim()?.take(120)
                ?.takeIf { it.isNotEmpty() } ?: continue

            val brand = optionalString(map["brand"], 48)
            val category = optionalString(map["category"], 64)
            val gender = optionalString(map["gender"], 16)
            val tags = (map["tags"] as? List<*>)
                ?.mapNotNull { optionalString(it, 24) }
                ?.distinct()
                ?.take(3)
                .orEmpty()

            validated.add(
                LlmBatchItemResult(
                    fingerprint = fp,
                    score = score,
                    confidence = confidence,
                    reason = reason,
                    brand = brand,
                    category = category,
                    gender = gender,
                    styleTags = tags
                )
            )
        }

        return validated
    }

    fun encodeSingleCacheEntry(result: LlmBatchItemResult): String = buildString {
        append('{')
        append("\"fp\":").append(jsonString(result.fingerprint))
        append(",\"score\":").append(result.score)
        append(",\"confidence\":").append(result.confidence)
        append(",\"reason\":").append(jsonString(result.reason))
        result.brand?.let { append(",\"brand\":").append(jsonString(it)) }
        result.category?.let { append(",\"category\":").append(jsonString(it)) }
        result.gender?.let { append(",\"gender\":").append(jsonString(it)) }
        if (result.styleTags.isNotEmpty()) {
            append(",\"tags\":").append(jsonStringList(result.styleTags))
        }
        append('}')
    }

    fun decodeSingleCacheEntry(json: String): LlmBatchItemResult? {
        val wrapped = "{\"items\":[$json]}"
        val map = runCatching { SimpleJsonParser.parse(json) }.getOrNull() as? Map<*, *>
            ?: return null
        val fp = (map["fp"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return parseAndValidateBatchResponse(wrapped, setOf(fp)).firstOrNull()
    }

    private fun extractJsonObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun optionalString(raw: Any?, maxLen: Int): String? {
        val value = (raw as? String)?.trim() ?: return null
        if (value.isEmpty() || value.equals("null", ignoreCase = true)) return null
        return value.take(maxLen)
    }

    private fun jsonStringList(values: List<String>): String =
        values.joinToString(prefix = "[", postfix = "]", separator = ",") { jsonString(it) }

    private fun jsonString(value: String): String = buildString(value.length + 2) {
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
}
