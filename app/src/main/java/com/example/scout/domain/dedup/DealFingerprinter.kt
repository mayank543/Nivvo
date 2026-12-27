package com.example.scout.domain.dedup

import java.net.URI
import java.security.MessageDigest

data class ExtractedUrlInfo(
    val rawUrl: String,
    val normalizedUrl: String
)

object DealFingerprinter {

    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val TRAILING_PUNCTUATION = setOf('.', ',', ';', ':', ')', ']', '}', '!', '?')

    private val TRACKING_PARAM_NAMES = setOf(
        "fbclid",
        "gclid",
        "dclid",
        "ref",
        "ref_",
        "tag",
        "linkcode",
        "camp",
        "creative",
        "creativeasin",
        "psc",
        "affid",
        "affextparam1",
        "affextparam2",
        "cmpid",
        "icid",
        "srsltid",
        "smid",
        "th",
        "source",
        "spm"
    )

    private val TRACKING_PARAM_PREFIXES = listOf(
        "utm_",
        "pf_rd_",
        "pd_rd_",
        "ga_"
    )

    fun extractFirstUrl(text: String): ExtractedUrlInfo? {
        for (match in URL_REGEX.findAll(text)) {
            val cleaned = trimTrailingPunctuation(match.value)
            val normalized = normalizeUrl(cleaned)
            if (normalized != null) {
                return ExtractedUrlInfo(rawUrl = cleaned, normalizedUrl = normalized)
            }
        }
        return null
    }

    fun normalizeUrl(rawUrl: String): String? = runCatching {
        val uri = URI(rawUrl.trim())
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null

        val portPart = if (uri.port != -1 &&
            !((scheme == "http" && uri.port == 80) || (scheme == "https" && uri.port == 443))
        ) {
            ":${uri.port}"
        } else {
            ""
        }

        val rawPath = uri.rawPath.orEmpty()
        val path = when {
            rawPath.isEmpty() -> ""
            rawPath.length > 1 && rawPath.endsWith("/") -> rawPath.dropLast(1)
            else -> rawPath
        }

        val filteredQuery = uri.rawQuery
            ?.split('&')
            ?.filter { it.isNotBlank() }
            ?.filterNot { pair ->
                val key = pair.substringBefore('=').lowercase()
                isTrackingParam(key)
            }
            ?.sorted()
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("&")

        buildString {
            append(scheme)
            append("://")
            append(host)
            append(portPart)
            append(path)
            if (filteredQuery != null) {
                append('?')
                append(filteredQuery)
            }
        }
    }.getOrNull()

    fun computeFingerprint(normalizedUrl: String?, rawTitle: String?, rawText: String): String {
        val canonicalKey = if (!normalizedUrl.isNullOrBlank()) {
            "url:$normalizedUrl"
        } else {
            val combined = listOfNotNull(rawTitle?.trim(), rawText.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" ")
                .lowercase()
                .replace(Regex("""\s+"""), " ")
                .trim()
            "text:$combined"
        }
        return sha256Hex(canonicalKey)
    }

    fun displayHost(url: String?): String? = url?.let {
        runCatching { URI(it).host?.lowercase()?.removePrefix("www.") }.getOrNull()
    }

    private fun isTrackingParam(lowerKey: String): Boolean =
        lowerKey in TRACKING_PARAM_NAMES || TRACKING_PARAM_PREFIXES.any { lowerKey.startsWith(it) }

    private fun trimTrailingPunctuation(url: String): String {
        var end = url.length
        while (end > 0 && url[end - 1] in TRAILING_PUNCTUATION) {
            end--
        }
        return url.substring(0, end)
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (byte in digest) {
            val value = byte.toInt() and 0xFF
            hex.append(HEX_CHARS[value ushr 4])
            hex.append(HEX_CHARS[value and 0x0F])
        }
        return hex.toString()
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
