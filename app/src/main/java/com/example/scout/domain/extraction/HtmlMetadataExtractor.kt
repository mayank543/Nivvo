package com.example.scout.domain.extraction

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import java.net.URI

/**
 * Extracts structured product facts from raw HTML following Scout's preferred order:
 * 1. JSON-LD (schema.org/Product)
 * 2. Open Graph / Twitter Card / product meta tags
 * 3. Cleaned HTML <title> tag as a final title-only fallback
 */
object HtmlMetadataExtractor {

    private val JSON_LD_SCRIPT_REGEX = Regex(
        pattern = """<script\b[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val META_TAG_REGEX = Regex(
        pattern = """<meta\b[^>]*>""",
        option = RegexOption.IGNORE_CASE
    )

    private val HTML_TITLE_REGEX = Regex(
        pattern = """<title\b[^>]*>(.*?)</title>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val ATTR_REGEX = Regex(
        pattern = """([a-zA-Z_:][\w:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))"""
    )

    private val TITLE_SITE_SUFFIX_REGEX = Regex(
        pattern = """\s*[|:–-]\s*(?:buy\s+.*online|amazon\.in|flipkart\.com|myntra|decathlon\s*india?|ajio).*$""",
        option = RegexOption.IGNORE_CASE
    )

    fun extract(
        dealId: String,
        html: String,
        pageUrl: String,
        nowEpochMillis: Long
    ): ExtractedProduct? {
        val normalizedPageUrl = DealFingerprinter.normalizeUrl(pageUrl) ?: pageUrl
        val jsonLdProduct = extractFromJsonLd(dealId, html, normalizedPageUrl, nowEpochMillis)
        val openGraphProduct = extractFromOpenGraph(dealId, html, normalizedPageUrl, nowEpochMillis)

        return when {
            jsonLdProduct != null && openGraphProduct != null -> merge(jsonLdProduct, openGraphProduct)
            jsonLdProduct != null -> jsonLdProduct
            openGraphProduct != null -> openGraphProduct
            else -> extractFromHtmlTitle(dealId, html, normalizedPageUrl, nowEpochMillis)
        }
    }

    private fun extractFromJsonLd(
        dealId: String,
        html: String,
        pageUrl: String,
        nowEpochMillis: Long
    ): ExtractedProduct? {
        for (match in JSON_LD_SCRIPT_REGEX.findAll(html)) {
            val rawJson = match.groupValues[1].trim()
            if (rawJson.isEmpty()) continue
            val parsed = runCatching { SimpleJsonParser.parse(rawJson) }.getOrNull() ?: continue
            val productMap = findProductNode(parsed) ?: continue

            val title = asCleanString(productMap["name"])
            val brand = extractBrand(productMap["brand"])
            val category = asCleanString(productMap["category"])
            val description = asCleanString(productMap["description"])
            val imageUrl = extractImageUrl(productMap["image"], pageUrl)
            val rawUrl = asCleanString(productMap["url"]) ?: pageUrl
            val canonicalUrl = DealFingerprinter.normalizeUrl(rawUrl) ?: pageUrl

            val offer = extractOfferPrices(productMap["offers"])
            val sellingPrice = offer?.sellingPriceInr
            val mrp = offer?.mrpInr?.takeIf { sellingPrice == null || it >= sellingPrice }
            val discount = DealTextParser.computeDiscountPercent(sellingPrice, mrp)

            if (title == null && sellingPrice == null) continue

            val confidence = if (title != null && sellingPrice != null) {
                ExtractionConfidence.HIGH
            } else {
                ExtractionConfidence.MEDIUM
            }

            return ExtractedProduct(
                dealId = dealId,
                title = title,
                brand = brand,
                category = category,
                description = description,
                sellingPriceInr = sellingPrice,
                mrpInr = mrp,
                advertisedDiscountPercent = discount,
                retailer = RetailerCatalog.retailerForUrl(canonicalUrl),
                imageUrl = imageUrl,
                canonicalUrl = canonicalUrl,
                source = ExtractionSource.JSON_LD,
                confidence = confidence,
                provenance = "JSON-LD product schema",
                extractedAtEpochMillis = nowEpochMillis
            )
        }
        return null
    }

    private fun findProductNode(node: Any?): Map<String, Any?>? {
        return when (node) {
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                val map = node as Map<String, Any?>
                val typeValue = map["@type"]
                if (isProductType(typeValue)) return map
                val graph = map["@graph"]
                if (graph != null) return findProductNode(graph)
                null
            }
            is List<*> -> node.firstNotNullOfOrNull { findProductNode(it) }
            else -> null
        }
    }

    private fun isProductType(typeValue: Any?): Boolean = when (typeValue) {
        is String -> typeValue.equals("Product", ignoreCase = true) ||
            typeValue.endsWith("/Product", ignoreCase = true)
        is List<*> -> typeValue.any { isProductType(it) }
        else -> false
    }

    private fun extractBrand(raw: Any?): String? = when (raw) {
        is String -> asCleanString(raw)
        is Map<*, *> -> asCleanString(raw["name"])
        else -> null
    }

    private fun extractImageUrl(raw: Any?, pageUrl: String): String? = when (raw) {
        is String -> asCleanHttpUrl(raw, pageUrl)
        is List<*> -> raw.firstNotNullOfOrNull { extractImageUrl(it, pageUrl) }
        is Map<*, *> -> asCleanHttpUrl(raw["url"] as? String, pageUrl)
        else -> null
    }

    private data class OfferPrices(val sellingPriceInr: Double?, val mrpInr: Double?)

    private fun extractOfferPrices(rawOffers: Any?): OfferPrices? {
        val offerMap: Map<*, *> = when (rawOffers) {
            is Map<*, *> -> rawOffers
            is List<*> -> rawOffers.firstOrNull { it is Map<*, *> } as? Map<*, *> ?: return null
            else -> return null
        }

        val currency = asCleanString(offerMap["priceCurrency"])?.uppercase()
        if (currency != null && currency != "INR") return null

        val selling = parsePositiveDouble(offerMap["price"])
            ?: parsePositiveDouble(offerMap["lowPrice"])
        val high = parsePositiveDouble(offerMap["highPrice"])
        val specPrice = extractListPrice(offerMap["priceSpecification"])
        val mrp = listOfNotNull(specPrice, high)
            .firstOrNull { selling == null || it > selling }

        return OfferPrices(sellingPriceInr = selling, mrpInr = mrp)
    }

    private fun extractListPrice(rawSpec: Any?): Double? = when (rawSpec) {
        is Map<*, *> -> parsePositiveDouble(rawSpec["price"])
        is List<*> -> rawSpec.filterIsInstance<Map<*, *>>()
            .firstNotNullOfOrNull { map ->
                val type = asCleanString(map["priceType"])
                if (type != null && type.contains("ListPrice", ignoreCase = true)) {
                    parsePositiveDouble(map["price"])
                } else {
                    null
                }
            }
        else -> null
    }

    private fun extractFromOpenGraph(
        dealId: String,
        html: String,
        pageUrl: String,
        nowEpochMillis: Long
    ): ExtractedProduct? {
        val tags = mutableMapOf<String, String>()
        for (match in META_TAG_REGEX.findAll(html)) {
            val attrs = parseAttributes(match.value)
            val key = (attrs["property"] ?: attrs["name"])?.lowercase() ?: continue
            val content = attrs["content"]?.let(::unescapeHtml)?.trim() ?: continue
            if (content.isNotEmpty() && key !in tags) {
                tags[key] = content
            }
        }

        val title = (tags["og:title"] ?: tags["twitter:title"])
            ?.replace(TITLE_SITE_SUFFIX_REGEX, "")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val description = tags["og:description"] ?: tags["twitter:description"] ?: tags["description"]
        val imageUrl = listOf(
            tags["og:image:secure_url"],
            tags["og:image"],
            tags["og:image:url"],
            tags["twitter:image"],
            tags["twitter:image:src"]
        ).firstNotNullOfOrNull { asCleanHttpUrl(it, pageUrl) }
        val brand = tags["product:brand"] ?: tags["og:brand"]
        val canonicalUrl = tags["og:url"]?.let { DealFingerprinter.normalizeUrl(it) } ?: pageUrl

        val currency = (tags["product:price:currency"] ?: tags["og:price:currency"])?.uppercase()
        val sellingPrice = if (currency == null || currency == "INR") {
            parsePositiveDouble(tags["product:price:amount"] ?: tags["og:price:amount"])
        } else {
            null
        }

        if (title == null && sellingPrice == null && imageUrl == null) return null

        val confidence = if (title != null && sellingPrice != null) {
            ExtractionConfidence.MEDIUM
        } else {
            ExtractionConfidence.LOW
        }

        return ExtractedProduct(
            dealId = dealId,
            title = title,
            brand = brand,
            description = description,
            sellingPriceInr = sellingPrice,
            retailer = RetailerCatalog.retailerForUrl(canonicalUrl),
            imageUrl = imageUrl,
            canonicalUrl = canonicalUrl,
            source = ExtractionSource.OPEN_GRAPH,
            confidence = confidence,
            provenance = "Open Graph metadata",
            extractedAtEpochMillis = nowEpochMillis
        )
    }

    private fun extractFromHtmlTitle(
        dealId: String,
        html: String,
        pageUrl: String,
        nowEpochMillis: Long
    ): ExtractedProduct? {
        val rawTitle = HTML_TITLE_REGEX.find(html)?.groupValues?.get(1) ?: return null
        val cleaned = unescapeHtml(rawTitle)
            .replace(Regex("""\s+"""), " ")
            .replace(TITLE_SITE_SUFFIX_REGEX, "")
            .trim()
            .takeIf { it.length >= 4 && !DealTextParser.isGenericOrChannelTitle(it) }
            ?: return null

        return ExtractedProduct(
            dealId = dealId,
            title = cleaned.take(120),
            retailer = RetailerCatalog.retailerForUrl(pageUrl),
            canonicalUrl = pageUrl,
            source = ExtractionSource.OPEN_GRAPH,
            confidence = ExtractionConfidence.LOW,
            provenance = "Webpage title",
            extractedAtEpochMillis = nowEpochMillis
        )
    }

    private fun merge(primary: ExtractedProduct, fallback: ExtractedProduct): ExtractedProduct {
        val sellingPrice = primary.sellingPriceInr ?: fallback.sellingPriceInr
        val mrp = primary.mrpInr ?: fallback.mrpInr
        val discount = primary.advertisedDiscountPercent
            ?: DealTextParser.computeDiscountPercent(sellingPrice, mrp)
        val mergedProvenance = if (
            (primary.sellingPriceInr == null && fallback.sellingPriceInr != null) ||
            (primary.imageUrl == null && fallback.imageUrl != null) ||
            (primary.title == null && fallback.title != null)
        ) {
            "${primary.provenance} + ${fallback.provenance}"
        } else {
            primary.provenance
        }
        return primary.copy(
            title = primary.title ?: fallback.title,
            brand = primary.brand ?: fallback.brand,
            category = primary.category ?: fallback.category,
            description = primary.description ?: fallback.description,
            sellingPriceInr = sellingPrice,
            mrpInr = mrp,
            advertisedDiscountPercent = discount,
            retailer = primary.retailer ?: fallback.retailer,
            imageUrl = primary.imageUrl ?: fallback.imageUrl,
            provenance = mergedProvenance
        )
    }

    private fun parseAttributes(tag: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (match in ATTR_REGEX.findAll(tag)) {
            val name = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifEmpty {
                match.groupValues[3].ifEmpty { match.groupValues[4] }
            }
            result[name] = value
        }
        return result
    }

    private fun asCleanString(value: Any?): String? =
        (value as? String)?.let(::unescapeHtml)?.trim()?.takeIf { it.isNotEmpty() }

    private fun asCleanHttpUrl(value: String?, pageUrl: String): String? {
        val cleaned = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val resolved = runCatching {
            when {
                cleaned.startsWith("//") -> "https:$cleaned"
                cleaned.startsWith("http://", ignoreCase = true) ||
                    cleaned.startsWith("https://", ignoreCase = true) -> cleaned
                else -> URI(pageUrl).resolve(cleaned).toString()
            }
        }.getOrNull() ?: return null
        return DealFingerprinter.normalizeUrl(resolved)
    }

    private fun parsePositiveDouble(value: Any?): Double? {
        val parsed = when (value) {
            is Number -> value.toDouble()
            is String -> value.replace(",", "").replace("₹", "").trim().toDoubleOrNull()
            else -> null
        } ?: return null
        return parsed.takeIf { it > 0.0 && it < 10_000_000.0 }
    }

    private fun unescapeHtml(input: String): String =
        input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
}
