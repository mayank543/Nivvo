package com.example.scout.domain.extraction

import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.RawDealInput
import kotlin.math.roundToInt

/**
 * Deterministic parser for unstructured deal messages (Telegram, notifications, manual notes).
 *
 * Extracts only explicitly stated INR amounts, MRP, discount %, and URL retailer.
 * Leaves unknown fields null rather than guessing.
 */
object DealTextParser {

    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    private val MRP_REGEX = Regex(
        pattern = """(?:\bm\.?r\.?p\.?|\bwas|\bworth|\bactual\s+price|\blisted\s+price)\s*[:=-]?\s*(?:₹|rs\.?|inr)?\s*([\d,]+(?:\.\d{1,2})?)""",
        option = RegexOption.IGNORE_CASE
    )

    private val SELLING_PRICE_REGEX = Regex(
        pattern = """(?:@|\bat\b|\bnow\b|\bfor\b|\boffer\s+price|\bdeal\s+price|\bprice\b)\s*[:=-]?\s*(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)""",
        option = RegexOption.IGNORE_CASE
    )

    private val GENERIC_INR_REGEX = Regex(
        pattern = """(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)""",
        option = RegexOption.IGNORE_CASE
    )

    private val DISCOUNT_REGEX = Regex(
        pattern = """(\d{1,2})\s*%\s*(?:off|discount)\b""",
        option = RegexOption.IGNORE_CASE
    )

    fun parse(deal: RawDealInput, nowEpochMillis: Long): ExtractedProduct? {
        val combined = listOfNotNull(deal.rawTitle, deal.rawText)
            .joinToString("\n")
            .trim()
        if (combined.isEmpty()) return null

        val mrp = MRP_REGEX.find(combined)?.groupValues?.get(1)?.let(::parseAmount)
        val explicitSelling = SELLING_PRICE_REGEX.find(combined)?.groupValues?.get(1)?.let(::parseAmount)

        val sellingPrice = explicitSelling ?: GENERIC_INR_REGEX.findAll(combined)
            .mapNotNull { parseAmount(it.groupValues[1]) }
            .firstOrNull { amount -> mrp == null || amount != mrp }

        val validMrp = mrp?.takeIf { sellingPrice == null || it >= sellingPrice }
        val explicitDiscount = DISCOUNT_REGEX.find(combined)
            ?.groupValues?.get(1)
            ?.toIntOrNull()
            ?.takeIf { it in 1..95 }

        val computedDiscount = explicitDiscount ?: computeDiscountPercent(sellingPrice, validMrp)
        val retailer = RetailerCatalog.retailerForUrl(deal.normalizedUrl ?: deal.extractedUrl)
        val cleanedTitle = deriveTitle(deal.rawTitle, deal.rawText)

        if (cleanedTitle == null && sellingPrice == null && validMrp == null && computedDiscount == null && retailer == null) {
            return null
        }

        val confidence = when {
            sellingPrice != null && (cleanedTitle != null || retailer != null) -> ExtractionConfidence.MEDIUM
            else -> ExtractionConfidence.LOW
        }

        return ExtractedProduct(
            dealId = deal.id,
            title = cleanedTitle,
            sellingPriceInr = sellingPrice,
            mrpInr = validMrp,
            advertisedDiscountPercent = computedDiscount,
            retailer = retailer,
            canonicalUrl = deal.normalizedUrl ?: deal.extractedUrl,
            source = ExtractionSource.TEXT_HEURISTIC,
            confidence = confidence,
            provenance = "Parsed from deal text",
            extractedAtEpochMillis = nowEpochMillis
        )
    }

    fun computeDiscountPercent(sellingPrice: Double?, mrp: Double?): Int? {
        if (sellingPrice == null || mrp == null || mrp <= 0.0 || sellingPrice <= 0.0) return null
        if (sellingPrice >= mrp) return null
        val pct = (((mrp - sellingPrice) / mrp) * 100.0).roundToInt()
        return pct.takeIf { it in 1..95 }
    }

    private fun parseAmount(raw: String): Double? {
        val cleaned = raw.replace(",", "").trim()
        val value = cleaned.toDoubleOrNull() ?: return null
        return value.takeIf { it > 0.0 && it < 10_000_000.0 }
    }

    private fun deriveTitle(rawTitle: String?, rawText: String): String? {
        val titleCandidate = rawTitle?.replace(URL_REGEX, "")?.trim()
        if (!titleCandidate.isNullOrBlank()) return titleCandidate.take(140)
        return rawText
            .replace(URL_REGEX, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.take(140)
    }
}
