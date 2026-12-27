package com.example.scout.domain.ingestion

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.repository.DealRepository
import java.util.UUID

class IngestRawDealUseCase(
    private val dealRepository: DealRepository,
    private val clock: () -> Long = System::currentTimeMillis
) {
    suspend operator fun invoke(
        source: DealSource,
        rawText: String,
        rawTitle: String? = null,
        sourcePackage: String? = null
    ): DealIngestionOutcome {
        val cleanedTitle = rawTitle?.trim()?.take(MAX_TITLE_LENGTH)?.takeIf { it.isNotEmpty() }
        val cleanedText = rawText.trim().take(MAX_TEXT_LENGTH)
        if (cleanedTitle == null && cleanedText.isEmpty()) {
            return DealIngestionOutcome.IgnoredEmpty
        }

        val urlInfo = DealFingerprinter.extractFirstUrl(cleanedText)
            ?: cleanedTitle?.let { DealFingerprinter.extractFirstUrl(it) }

        val fingerprint = DealFingerprinter.computeFingerprint(
            normalizedUrl = urlInfo?.normalizedUrl,
            rawTitle = cleanedTitle,
            rawText = cleanedText
        )

        val deal = RawDealInput(
            id = UUID.randomUUID().toString(),
            source = source,
            sourcePackage = sourcePackage?.trim()?.takeIf { it.isNotEmpty() },
            rawTitle = cleanedTitle,
            rawText = cleanedText.ifEmpty { cleanedTitle.orEmpty() },
            extractedUrl = urlInfo?.rawUrl,
            normalizedUrl = urlInfo?.normalizedUrl,
            fingerprint = fingerprint,
            receivedAtEpochMillis = clock()
        )

        return if (dealRepository.insertIfNew(deal)) {
            DealIngestionOutcome.Saved(deal)
        } else {
            DealIngestionOutcome.Duplicate(fingerprint)
        }
    }

    companion object {
        const val MAX_TITLE_LENGTH = 300
        const val MAX_TEXT_LENGTH = 4_000
    }
}
