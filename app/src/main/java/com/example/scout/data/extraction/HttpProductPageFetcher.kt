package com.example.scout.data.extraction

import com.example.scout.domain.extraction.ProductPageFetcher
import com.example.scout.domain.model.PageFetchResult
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Best-effort HTTP HTML fetcher with strict timeouts, size limits, manual redirect cap,
 * and immediate bail-out on anti-bot/CAPTCHA challenge pages.
 */
class HttpProductPageFetcher : ProductPageFetcher {

    override suspend fun fetchHtml(url: String): PageFetchResult = withContext(Dispatchers.IO) {
        runCatching { fetchWithRedirects(url, maxRedirects = MAX_REDIRECTS) }
            .getOrElse { error ->
                PageFetchResult.Failed(error.message ?: "Network error")
            }
    }

    private fun fetchWithRedirects(startUrl: String, maxRedirects: Int): PageFetchResult {
        var currentUrl = startUrl
        repeat(maxRedirects + 1) {
            val uri = runCatching { URI(currentUrl) }.getOrNull()
                ?: return PageFetchResult.Failed("Invalid URL")
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                return PageFetchResult.Failed("Unsupported URL scheme")
            }

            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.1")
                setRequestProperty("Accept-Language", "en-IN,en;q=0.9")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
                )
            }

            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: return PageFetchResult.Failed("Redirect missing target URL")
                    currentUrl = URI(currentUrl).resolve(location).toString()
                    return@repeat
                }
                if (status == HttpURLConnection.HTTP_FORBIDDEN || status == 429) {
                    return PageFetchResult.Blocked("HTTP $status")
                }
                if (status !in 200..299) {
                    return PageFetchResult.Failed("HTTP $status")
                }

                val contentType = connection.contentType?.lowercase().orEmpty()
                if (contentType.isNotEmpty() && !contentType.contains("html") && !contentType.contains("xml")) {
                    return PageFetchResult.Failed("Non-HTML response")
                }

                val body = readBoundedUtf8(connection)
                if (looksLikeBotChallenge(body)) {
                    return PageFetchResult.Blocked("Bot check or CAPTCHA page")
                }
                return PageFetchResult.Html(finalUrl = currentUrl, body = body)
            } finally {
                connection.disconnect()
            }
        }
        return PageFetchResult.Failed("Too many redirects")
    }

    private fun readBoundedUtf8(connection: HttpURLConnection): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        connection.inputStream.use { stream ->
            while (total < MAX_BODY_BYTES) {
                val read = stream.read(buffer, 0, minOf(buffer.size, MAX_BODY_BYTES - total))
                if (read == -1) break
                output.write(buffer, 0, read)
                total += read
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun looksLikeBotChallenge(html: String): Boolean {
        val sample = html.take(4_000).lowercase()
        return BOT_MARKERS.any { marker -> sample.contains(marker) }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 7_000
        private const val MAX_REDIRECTS = 5
        private const val MAX_BODY_BYTES = 512 * 1024

        private val BOT_MARKERS = listOf(
            "api-services-support@amazon.com",
            "enter the characters you see below",
            "robot check",
            "cf-challenge",
            "verify you are human"
        )
    }
}
