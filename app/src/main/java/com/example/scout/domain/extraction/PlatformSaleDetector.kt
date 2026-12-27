package com.example.scout.domain.extraction

import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.RawDealInput
import java.net.URI

/**
 * Compact summary of a platform-wide sale announcement (e.g. "Myntra End of Reason Sale — Up to 75% off").
 * Shown in its own live-sales strip instead of cluttering the product feed cards.
 */
data class PlatformSale(
    val id: String,
    val platform: String,
    val headline: String,
    val discountPercent: Int? = null,
    val discountLabel: String? = null,
    val timeWindow: String? = null,
    val url: String? = null,
    val linkHost: String? = null,
    val lastSeenEpochMillis: Long,
    val updateCount: Int = 1,
    val sourceDealIds: List<String> = emptyList()
)

object PlatformSaleDetector {

    const val DEFAULT_MAX_AGE_MILLIS: Long = 48L * 60L * 60L * 1000L

    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val SINGLE_PRICE_REGEX = Regex("""(?:₹|rs\.?|inr)\s*[\d,]+(?:\.\d{1,2})?""", RegexOption.IGNORE_CASE)

    private val SALE_EVENT_REGEX = Regex(
        pattern = """\b(sale|end\s+of\s+reason|eors|big\s+billion|great\s+indian|big\s+saving|fashion\s+fest|mega\s+sale|flash\s+sale|clearance|festival\s+sale|sitewide|storewide|entire\s+store|goes?\s+live|going\s+live|is\s+live|live\s+now|early\s+access|starts?\s+(?:today|tonight|now|at))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val BROAD_DISCOUNT_REGEX = Regex(
        pattern = """\b(up\s*to|upto|flat|min\.?|minimum)\s*(\d{1,2})\s*(?:\s*[-–to]+\s*(\d{1,2}))?\s*%\s*(?:off|discount)?\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val SIMPLE_DISCOUNT_REGEX = Regex(
        pattern = """(\d{1,2})\s*%\s*(?:off|discount)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val EXCLUDED_SALE_TOPIC_REGEX = Regex(
        pattern = """\b(grocery|food|kitchen|cookware|appliance|appliances|electronics?|smart\s*tv|tv|geyser|geezer|furniture|baby|kids?|diapers?|saree|kurti|women'?s\s+only|lipstick|makeup)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val SPECIFIC_PRODUCT_REGEX = Regex(
        pattern = """\b(t-?shirt|polo|shirt|trouser|pant|chino|jean|jogger|sweatpant|track\s*pant|short|shorts|jacket|hoodie|sweatshirt|blazer|shoe|shoes|sneaker|loafer|boot|sandal|slider|watch|wallet|belt|backpack|face\s*wash|cleanser|sunscreen|moisturizer|serum|shampoo|trimmer|razor|perfume|cologne|deodorant)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val TIME_WINDOW_PATTERNS = listOf(
        // e.g. "valid till 31 Dec", "till Sunday 11:59 PM", "until 2 Jan"
        Regex("""\b(?:valid\s+)?(?:till|until|ends?\s+(?:on|by)?)\s+([a-z0-9: ]{3,22}?)(?=[.,!|\n]|$)""", RegexOption.IGNORE_CASE),
        // e.g. "28 - 31 Dec", "28 to 31 Dec"
        Regex("""\b(\d{1,2}\s*(?:[-–]|to)\s*\d{1,2}\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*)\b""", RegexOption.IGNORE_CASE),
        // e.g. "Dec 28 - Jan 2"
        Regex("""\b((?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\s+\d{1,2}\s*(?:[-–]|to)\s*(?:(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\s+)?\d{1,2})\b""", RegexOption.IGNORE_CASE),
        // e.g. "starts at 8 PM", "live from midnight"
        Regex("""\b(starts?\s+(?:at|from)\s+\d{1,2}(?::\d{2})?\s*(?:am|pm|midnight|tonight|today))\b""", RegexOption.IGNORE_CASE),
        // e.g. "for next 2 hours", "2 days left"
        Regex("""\b((?:for\s+)?next\s+\d+\s*(?:hrs?|hours?|days?)|\d+\s*(?:hrs?|hours?|days?)\s+left)\b""", RegexOption.IGNORE_CASE),
        // Simple deadlines
        Regex("""\b(ends?\s+midnight|ends?\s+tonight|ends?\s+today|today\s+only|tonight\s+only|last\s+day|final\s+hours?|live\s+now|going\s+live)\b""", RegexOption.IGNORE_CASE)
    )

    private val LEADING_NOISE_REGEX = Regex("""^[^\p{L}\p{N}]+""")
    private val HYPE_PREFIX_REGEX = Regex(
        pattern = """^(?:\s*(?:loot|mega\s+loot|deal\s+alert|sale\s+alert|alert|hurry|grab\s+now|don'?t\s+miss|live\s+now|check\s+now|breaking)\s*[:|!•\-]*\s*)+""",
        option = RegexOption.IGNORE_CASE
    )
    private val TRAILING_NOISE_REGEX = Regex(
        pattern = """(?:\s*[:|•\-]*\s*(?:grab\s+now|hurry|shop\s+now|check\s+link|buy\s+now|link\s*in\s*bio|open\s+app)\s*[!.]*)+$""",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Returns a [PlatformSale] if [deal] represents a broad platform-wide sale announcement
     * rather than a single specific product listing.
     */
    fun detect(deal: RawDealInput, enrichment: ExtractedProduct?): PlatformSale? {
        val url = (enrichment?.canonicalUrl ?: deal.extractedUrl ?: deal.normalizedUrl)
            ?.trim()
            ?.takeIf(::isSafeHttpUrl)

        val safeTitle = deal.rawTitle?.takeUnless { DealTextParser.isGenericOrChannelTitle(it) }
        val combined = listOfNotNull(safeTitle, deal.rawText).joinToString(" ").trim()
        if (combined.isEmpty()) return null

        val platform = resolvePlatform(url, enrichment, combined) ?: return null

        // Skip clearly non-target sale topics (grocery, appliances, women's makeup, etc.).
        if (EXCLUDED_SALE_TOPIC_REGEX.containsMatchIn(combined)) return null

        val hasSaleEvent = SALE_EVENT_REGEX.containsMatchIn(combined)
        val broadDiscountMatch = BROAD_DISCOUNT_REGEX.find(combined)
        val simpleDiscountMatch = SIMPLE_DISCOUNT_REGEX.find(combined)

        if (!hasSaleEvent && broadDiscountMatch == null) return null

        // Avoid pulling specific single-product deals (e.g. "Nike Running Shorts @ ₹899 Flat 50% off")
        // out of the main product feed.
        val hasSinglePrice = SINGLE_PRICE_REGEX.containsMatchIn(combined)
        val hasSpecificProduct = SPECIFIC_PRODUCT_REGEX.containsMatchIn(combined)
        if (hasSinglePrice && hasSpecificProduct) return null
        if (hasSinglePrice && !hasSaleEvent) return null

        val (discountPercent, discountLabel) = extractDiscount(broadDiscountMatch, simpleDiscountMatch)
        val timeWindow = extractTimeWindow(combined.replace(URL_REGEX, " "))
        val headline = extractHeadline(safeTitle, deal.rawText, platform)

        return PlatformSale(
            id = "sale:${deal.id}",
            platform = platform,
            headline = headline,
            discountPercent = discountPercent,
            discountLabel = discountLabel,
            timeWindow = timeWindow,
            url = url,
            linkHost = DealFingerprinter.displayHost(url),
            lastSeenEpochMillis = deal.receivedAtEpochMillis,
            updateCount = 1,
            sourceDealIds = listOf(deal.id)
        )
    }

    /**
     * Keeps only fresh sales within [maxAgeMillis] and collapses duplicate announcements for the
     * same platform into one summary card keeping the highest discount and latest link/timestamp.
     */
    fun groupActiveSales(
        sales: List<PlatformSale>,
        nowEpochMillis: Long,
        maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS
    ): List<PlatformSale> {
        val cutoff = nowEpochMillis - maxAgeMillis
        val fresh = sales.filter { it.lastSeenEpochMillis >= cutoff }
        if (fresh.isEmpty()) return emptyList()

        return fresh
            .groupBy { it.platform.lowercase() }
            .values
            .map { group ->
                val ordered = group.sortedByDescending { it.lastSeenEpochMillis }
                val newest = ordered.first()
                val bestDiscount = ordered
                    .filter { it.discountPercent != null }
                    .maxWithOrNull(compareBy<PlatformSale> { it.discountPercent }.thenBy { it.lastSeenEpochMillis })
                    ?: newest
                val bestTimeWindow = ordered
                    .firstOrNull { !it.timeWindow.isNullOrBlank() && !it.timeWindow.equals("Live now", ignoreCase = true) }
                    ?.timeWindow
                    ?: ordered.firstOrNull { !it.timeWindow.isNullOrBlank() }?.timeWindow
                val bestUrl = ordered.firstOrNull { !it.url.isNullOrBlank() }
                val bestHeadline = ordered
                    .firstOrNull { it.headline != "Live sale" }
                    ?.headline
                    ?: "Live sale"

                PlatformSale(
                    id = "platform:${newest.platform.lowercase()}",
                    platform = newest.platform,
                    headline = bestHeadline,
                    discountPercent = bestDiscount.discountPercent,
                    discountLabel = bestDiscount.discountLabel,
                    timeWindow = bestTimeWindow,
                    url = bestUrl?.url,
                    linkHost = bestUrl?.linkHost,
                    lastSeenEpochMillis = newest.lastSeenEpochMillis,
                    updateCount = ordered.size,
                    sourceDealIds = ordered.flatMap { it.sourceDealIds }.distinct()
                )
            }
            .sortedWith(
                compareByDescending<PlatformSale> { it.discountPercent ?: -1 }
                    .thenByDescending { it.lastSeenEpochMillis }
            )
    }

    private fun resolvePlatform(url: String?, enrichment: ExtractedProduct?, combined: String): String? {
        RetailerCatalog.knownRetailerForUrl(url)?.let { return it }
        enrichment?.retailer?.takeIf {
            !it.equals("telegram", ignoreCase = true) && !it.contains('.')
        }?.let { return it }
        return RetailerCatalog.retailerFromText(combined)
    }

    private fun extractDiscount(
        broadMatch: MatchResult?,
        simpleMatch: MatchResult?
    ): Pair<Int?, String?> {
        if (broadMatch != null) {
            val prefixRaw = broadMatch.groupValues[1].lowercase().replace(Regex("""\s+"""), " ").trim()
            val prefix = when {
                prefixRaw.startsWith("up") -> "Up to"
                prefixRaw.startsWith("flat") -> "Flat"
                prefixRaw.startsWith("min") -> "Min"
                else -> prefixRaw.replaceFirstChar { it.uppercase() }
            }
            val firstPct = broadMatch.groupValues[2].toIntOrNull()?.takeIf { it in 1..95 }
            val secondPct = broadMatch.groupValues[3].toIntOrNull()?.takeIf { it in 1..95 }
            if (firstPct != null) {
                val maxPct = maxOf(firstPct, secondPct ?: firstPct)
                val label = if (secondPct != null && secondPct > firstPct) {
                    "$prefix $firstPct–$secondPct% off"
                } else {
                    "$prefix $firstPct% off"
                }
                return maxPct to label
            }
        }
        val pct = simpleMatch?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..95 }
        return if (pct != null) pct to "$pct% off" else null to null
    }

    private fun extractTimeWindow(text: String): String? {
        for (pattern in TIME_WINDOW_PATTERNS) {
            val match = pattern.find(text) ?: continue
            val candidate = if (pattern == TIME_WINDOW_PATTERNS.first()) {
                val full = match.value
                full.trim()
            } else {
                match.groupValues[1].trim()
            }
            val cleaned = candidate
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '.', ',', '!', ':', '-', '|')
            if (cleaned.length in 4..32) {
                return cleaned.replaceFirstChar { it.uppercase() }
            }
        }
        return null
    }

    private fun extractHeadline(safeTitle: String?, rawText: String, platform: String): String {
        val candidates = listOfNotNull(safeTitle) + rawText.lineSequence().toList()
        for (line in candidates) {
            var clean = line
                .replace(URL_REGEX, " ")
                .replace(BROAD_DISCOUNT_REGEX, " ")
                .replace(SIMPLE_DISCOUNT_REGEX, " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            clean = clean.replace(LEADING_NOISE_REGEX, "")
            clean = clean.replace(HYPE_PREFIX_REGEX, "")
            clean = clean.replace(TRAILING_NOISE_REGEX, "")
            clean = clean.replace(Regex("""\b${Regex.escape(platform)}\b""", RegexOption.IGNORE_CASE), " ")
            clean = clean.replace(Regex("""\s+"""), " ")
                .trim(' ', ':', '|', '•', '-', '–', '!', '.', ',')
            if (clean.length in 4..55 && !DealTextParser.isGenericOrChannelTitle(clean)) {
                return clean
            }
        }
        return "Live sale"
    }

    private fun isSafeHttpUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        val scheme = uri.scheme?.lowercase()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}
