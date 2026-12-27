package com.example.scout.domain.ingestion

import com.example.scout.data.repository.InMemoryDealRepository
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IngestRawDealUseCaseTest {

    @Test
    fun invoke_emptyShare_returnsIgnoredEmpty() = runBlocking {
        val repo = InMemoryDealRepository()
        val useCase = IngestRawDealUseCase(repo, clock = { 100L })

        val outcome = useCase(DealSource.SHARE_SHEET, rawText = "   ", rawTitle = "  ")
        assertEquals(DealIngestionOutcome.IgnoredEmpty, outcome)
        assertTrue(repo.observeRecent().first().isEmpty())
    }

    @Test
    fun invoke_sameUrlWithDifferentTrackingParams_isDeduplicated() = runBlocking {
        val repo = InMemoryDealRepository()
        val useCase = IngestRawDealUseCase(repo, clock = { 100L })

        val first = useCase(
            source = DealSource.SHARE_SHEET,
            rawText = "Great price https://www.amazon.in/dp/B0123?tag=channel1-21"
        )
        val second = useCase(
            source = DealSource.MANUAL,
            rawText = "Repost https://www.amazon.in/dp/B0123?utm_source=telegram&ref=abc"
        )

        assertTrue(first is DealIngestionOutcome.Saved)
        assertTrue(second is DealIngestionOutcome.Duplicate)
        assertEquals(1, repo.observeRecent().first().size)
    }

    @Test
    fun invoke_extractsUrlFromTitleAndCapsLongText() = runBlocking {
        val repo = InMemoryDealRepository()
        val useCase = IngestRawDealUseCase(repo, clock = { 200L })

        val longBody = "a".repeat(IngestRawDealUseCase.MAX_TEXT_LENGTH + 500)
        val outcome = useCase(
            source = DealSource.SHARE_SHEET,
            rawTitle = "https://www.decathlon.in/p/bottle-42",
            rawText = longBody
        )

        assertTrue(outcome is DealIngestionOutcome.Saved)
        val saved = (outcome as DealIngestionOutcome.Saved).deal
        assertEquals("https://www.decathlon.in/p/bottle-42", saved.normalizedUrl)
        assertEquals(IngestRawDealUseCase.MAX_TEXT_LENGTH, saved.rawText.length)
    }
}
