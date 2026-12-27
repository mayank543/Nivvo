package com.example.scout.domain.extraction

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.EnrichmentOutcome
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.PageFetchResult
import com.example.scout.domain.model.RawDealInput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductEnricherTest {

    @Test
    fun enrich_blockedPage_fallsBackHonestlyToDealText() = runBlocking {
        val enricher = ProductEnricher(
            pageFetcher = object : ProductPageFetcher {
                override suspend fun fetchHtml(url: String) =
                    PageFetchResult.Blocked("Bot check or CAPTCHA page")
            },
            clock = { 100L }
        )
        val deal = RawDealInput(
            id = "d1",
            source = DealSource.NOTIFICATION,
            rawText = "Nike shorts @ ₹999 https://www.amazon.in/dp/B0123",
            extractedUrl = "https://www.amazon.in/dp/B0123",
            normalizedUrl = "https://www.amazon.in/dp/B0123",
            fingerprint = "fp1",
            receivedAtEpochMillis = 100L
        )

        val outcome = enricher.enrich(deal)
        assertTrue(outcome is EnrichmentOutcome.Enriched)
        val product = (outcome as EnrichmentOutcome.Enriched).product
        assertEquals(ExtractionSource.TEXT_HEURISTIC, product.source)
        assertEquals(999.0, product.sellingPriceInr ?: 0.0, 0.01)
        assertTrue(product.provenance.contains("blocked"))
    }

    @Test
    fun enrich_webMissingPrice_fillsPriceFromDealText() = runBlocking {
        val enricher = ProductEnricher(
            pageFetcher = object : ProductPageFetcher {
                override suspend fun fetchHtml(url: String) = PageFetchResult.Html(
                    finalUrl = "https://www.decathlon.in/p/bottle",
                    body = """<html><head><meta property="og:title" content="Steel Bottle 750ml"></head></html>"""
                )
            },
            clock = { 100L }
        )
        val deal = RawDealInput(
            id = "d2",
            source = DealSource.SHARE_SHEET,
            rawText = "Deal ₹549 MRP ₹899 https://www.decathlon.in/p/bottle",
            extractedUrl = "https://www.decathlon.in/p/bottle",
            normalizedUrl = "https://www.decathlon.in/p/bottle",
            fingerprint = "fp2",
            receivedAtEpochMillis = 100L
        )

        val outcome = enricher.enrich(deal) as EnrichmentOutcome.Enriched
        assertEquals("Steel Bottle 750ml", outcome.product.title)
        assertEquals(549.0, outcome.product.sellingPriceInr ?: 0.0, 0.01)
        assertEquals(899.0, outcome.product.mrpInr ?: 0.0, 0.01)
        assertTrue(outcome.product.provenance.contains("deal text"))
    }
}
