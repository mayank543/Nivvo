package com.example.scout.domain.extraction

import com.example.scout.domain.model.EnrichmentOutcome
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.PageFetchResult
import com.example.scout.domain.model.RawDealInput

/**
 * Orchestrates product enrichment in strict preference order:
 * 1. Structured webpage metadata (JSON-LD -> Open Graph) when a URL is available.
 * 2. Local heuristic parsing from the deal text to fill still-missing fields.
 *
 * Never invents missing fields and gracefully falls back when webpages are blocked/offline.
 */
class ProductEnricher(
    private val pageFetcher: ProductPageFetcher,
    private val clock: () -> Long = System::currentTimeMillis
) {
    suspend fun enrich(deal: RawDealInput): EnrichmentOutcome {
        val now = clock()
        val textProduct = DealTextParser.parse(deal, now)
        val targetUrl = deal.normalizedUrl ?: deal.extractedUrl

        if (targetUrl == null) {
            return if (textProduct != null) {
                EnrichmentOutcome.Enriched(textProduct)
            } else {
                EnrichmentOutcome.NoData("No URL or extractable product info found.")
            }
        }

        val fetchResult = pageFetcher.fetchHtml(targetUrl)
        val webProduct = when (fetchResult) {
            is PageFetchResult.Html -> HtmlMetadataExtractor.extract(
                dealId = deal.id,
                html = fetchResult.body,
                pageUrl = fetchResult.finalUrl,
                nowEpochMillis = now
            )
            is PageFetchResult.Blocked, is PageFetchResult.Failed -> null
        }

        val merged = when {
            webProduct != null && textProduct != null -> mergeWithTextFallback(webProduct, textProduct)
            webProduct != null -> webProduct
            textProduct != null -> {
                val suffix = when (fetchResult) {
                    is PageFetchResult.Blocked -> " (webpage blocked: ${fetchResult.reason})"
                    is PageFetchResult.Failed -> " (webpage unavailable: ${fetchResult.reason})"
                    is PageFetchResult.Html -> " (no structured metadata on page)"
                }
                textProduct.copy(provenance = textProduct.provenance + suffix)
            }
            else -> null
        }

        return if (merged != null) {
            EnrichmentOutcome.Enriched(merged)
        } else {
            val reason = when (fetchResult) {
                is PageFetchResult.Blocked -> fetchResult.reason
                is PageFetchResult.Failed -> fetchResult.reason
                is PageFetchResult.Html -> "No structured product metadata found."
            }
            EnrichmentOutcome.NoData(reason)
        }
    }

    private fun mergeWithTextFallback(
        web: ExtractedProduct,
        text: ExtractedProduct
    ): ExtractedProduct {
        val sellingPrice = web.sellingPriceInr ?: text.sellingPriceInr
        val mrp = web.mrpInr ?: text.mrpInr
        val discount = web.advertisedDiscountPercent
            ?: text.advertisedDiscountPercent
            ?: DealTextParser.computeDiscountPercent(sellingPrice, mrp)
        val usedTextPrice = web.sellingPriceInr == null && text.sellingPriceInr != null
        val provenance = if (usedTextPrice) {
            "${web.provenance} + price from deal text"
        } else {
            web.provenance
        }
        return web.copy(
            title = web.title ?: text.title,
            sellingPriceInr = sellingPrice,
            mrpInr = mrp,
            advertisedDiscountPercent = discount,
            retailer = web.retailer ?: text.retailer,
            provenance = provenance
        )
    }
}
