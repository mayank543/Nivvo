package com.example.scout.domain.learning

import com.example.scout.domain.dedup.DealFingerprinter

/**
 * Classifies shared text/links without ever scraping third-party sites (such as Instagram).
 * When a shared link has little or no accompanying product text, marks `needsContext = true`
 * so the Share sheet asks the user for a brief optional note or screenshot.
 */
object ShareIntentClassifier {

    private val NO_CONTENT_HOST_HINTS = listOf(
        "instagram.com",
        "instagr.am",
        "pin.it",
        "pinterest.com",
        "threads.net",
        "x.com",
        "twitter.com",
        "youtube.com",
        "youtu.be"
    )

    data class TextShareAssessment(
        val kind: SharedItemKind,
        val extractedUrl: String?,
        val normalizedUrl: String?,
        val fingerprint: String,
        val needsContext: Boolean
    )

    fun assessTextShare(rawSubject: String?, rawText: String): TextShareAssessment {
        val cleanedText = rawText.trim()
        val urlInfo = DealFingerprinter.extractFirstUrl(cleanedText)
            ?: rawSubject?.let(DealFingerprinter::extractFirstUrl)
        val remainingText = if (urlInfo != null) {
            cleanedText.replace(urlInfo.rawUrl, "").trim()
        } else {
            cleanedText
        }

        val host = DealFingerprinter.displayHost(urlInfo?.normalizedUrl ?: urlInfo?.rawUrl)
        val isNoContentSocialHost = host != null && NO_CONTENT_HOST_HINTS.any { hint ->
            host == hint || host.endsWith(".$hint")
        }
        val kind = if (urlInfo != null && remainingText.length < 24) {
            SharedItemKind.LINK
        } else {
            SharedItemKind.TEXT
        }
        val needsContext = urlInfo != null && (isNoContentSocialHost || remainingText.length < 12)
        val fingerprint = DealFingerprinter.computeFingerprint(
            normalizedUrl = urlInfo?.normalizedUrl,
            rawTitle = rawSubject,
            rawText = cleanedText.ifEmpty { rawSubject.orEmpty() }
        )

        return TextShareAssessment(
            kind = kind,
            extractedUrl = urlInfo?.rawUrl,
            normalizedUrl = urlInfo?.normalizedUrl,
            fingerprint = fingerprint,
            needsContext = needsContext
        )
    }
}
