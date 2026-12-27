package com.example.scout.domain.extraction

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.RawDealInput
import kotlin.math.roundToInt

/**
 * Deterministic parser for unstructured deal messages (Telegram, notifications, manual notes).
 *
 * Strips promotional hype ("LOOT!!", "HURRY", URLs, coupon noise) and skips generic
 * Telegram channel names (e.g. "Crazy Deals") so the actual product name from the message
 * body is surfaced. Leaves unknown fields null rather than guessing.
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

    private val HYPE_PREFIX_REGEX = Regex(
        pattern = """^(?:\s*(?:loot|mega\s+loot|deal\s+alert|flash\s+sale|price\s+drop|steal\s+deal|hot\s+deal|limited\s+time|hurry|grab\s+now|buy\s+now|apply\s+coupon|flat\s+\d{1,2}%\s*off|upto\s+\d{1,2}%\s*off|up\s+to\s+\d{1,2}%\s*off|myntra|flipkart|amazon|decathlon|ajio)\s*[:|!•\-]*\s*)+""",
        option = RegexOption.IGNORE_CASE
    )

    private val HYPE_SUFFIX_REGEX = Regex(
        pattern = """(?:\s*[:|•\-]*\s*(?:grab\s+now|hurry|buy\s+now|buy\s+fast|link\s*in\s*bio|limited\s+stock|limited\s+time|fast|order\s+now|check\s+link|link)\s*[!.]*)+$""",
        option = RegexOption.IGNORE_CASE
    )

    private val TRAILING_PRICE_CLAUSE_REGEX = Regex(
        pattern = """\s*(?:@|\bat\b|\bfor\b|\bnow\b|\bm\.?r\.?p\.?|\(\s*\d{1,2}%\s*off\s*\)).*$""",
        option = RegexOption.IGNORE_CASE
    )

    private val CHANNEL_NAME_REGEX = Regex(
        pattern = """^(?:(?:crazy|loot|mega|hot|best|top|daily|super|flash|india|online|shopping|budget|steal|big|smart|cheap)\s+)*(?:deals?|loots?|offers?|alerts?|discounts?|coupons?|updates?|hub|zone|channel|bazaar|store|adda|world|guru|wala|india)(?:\s+(?:india|hub|zone|official|channel|daily|updates?|alerts?|24x7|24/7|club|adda|loot))*\s*(?:\([^)]*\))?$""",
        option = RegexOption.IGNORE_CASE
    )

    private val MESSAGE_COUNT_SUFFIX_REGEX = Regex("""\s*\(\d+\s+(?:new\s+)?messages?\)\s*$""", RegexOption.IGNORE_CASE)
    private val LEADING_SYMBOLS_REGEX = Regex("""^[^\p{L}\p{N}]+""")

    private val KNOWN_BRANDS = listOf(
        "U.S. Polo Assn.", "Under Armour", "New Balance", "Allen Solly", "Peter England",
        "Tommy Hilfiger", "Louis Philippe", "Van Heusen", "Marks & Spencer", "Jack & Jones",
        "Rare Rabbit", "The Bear House", "Snitch", "Beyoung", "The Souled Store",
        "Nike", "Adidas", "Puma", "Reebok", "Decathlon", "Kalenji", "Quechua", "Domyos",
        "Asics", "Skechers", "HRX", "Roadster", "Levi's", "Levis", "Wrogn", "Mast & Harbour",
        "Zara", "H&M", "Uniqlo", "Arrow", "Mufti", "Flying Machine", "Pepe Jeans",
        "Raymond", "Woodland", "Clarks", "Birkenstock", "Crocs", "Campus", "Red Tape",
        "CeraVe", "Cetaphil", "Minimalist", "The Derma Co", "Derma Co", "Neutrogena",
        "La Roche-Posay", "Bioderma", "Re'equil", "Reequil", "Dot & Key", "Plum",
        "Garnier", "Nivea", "Pond's", "Ponds", "Vaseline", "Himalaya", "Mamaearth",
        "Beardo", "Ustraa", "Bombay Shaving Company", "Gillette", "Philips", "Braun",
        "Milton", "Cello", "Borosil", "Sony", "JBL", "boAt", "Noise", "Samsung", "Apple", "OnePlus"
    )

    private val KNOWN_RETAILER_NAMES = setOf(
        "myntra", "flipkart", "amazon", "amazon india", "decathlon", "decathlon india", "ajio", "telegram"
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
            ?: detectRetailerFromText(combined)
        val brand = detectBrand(combined)
        val category = detectCategory(combined)
        val cleanedTitle = cleanProductTitle(
            rawTitle = deal.rawTitle,
            rawText = deal.rawText,
            preferBody = deal.source == DealSource.NOTIFICATION
        )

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
            brand = brand,
            category = category,
            sellingPriceInr = sellingPrice,
            mrpInr = validMrp,
            advertisedDiscountPercent = computedDiscount,
            retailer = retailer,
            canonicalUrl = deal.normalizedUrl ?: deal.extractedUrl,
            source = ExtractionSource.TEXT_HEURISTIC,
            confidence = confidence,
            provenance = "Deal message text",
            extractedAtEpochMillis = nowEpochMillis
        )
    }

    /**
     * Returns true when a notification title is just a retailer or Telegram deal-channel name
     * (e.g. "Crazy Deals", "Loot Deals India", "Myntra") rather than a product name.
     */
    fun isGenericOrChannelTitle(title: String?): Boolean {
        val clean = title
            ?.replace(MESSAGE_COUNT_SUFFIX_REGEX, "")
            ?.replace(LEADING_SYMBOLS_REGEX, "")
            ?.trim()
            ?.lowercase()
            ?: return true
        if (clean.isEmpty()) return true
        if (clean in KNOWN_RETAILER_NAMES) return true
        if (CHANNEL_NAME_REGEX.matches(clean)) return true
        return false
    }

    fun cleanProductTitle(
        rawTitle: String?,
        rawText: String,
        preferBody: Boolean = false
    ): String? {
        val bodyLines = rawText.lineSequence()
            .map(::sanitizeLine)
            .filter { it.isNotEmpty() && !isGenericOrChannelTitle(it) }
            .toList()

        val titleLines = rawTitle
            ?.takeUnless { isGenericOrChannelTitle(it) }
            ?.lineSequence()
            ?.map(::sanitizeLine)
            ?.filter { it.isNotEmpty() && !isGenericOrChannelTitle(it) }
            ?.toList()
            .orEmpty()

        val ordered = if (preferBody) bodyLines + titleLines else titleLines + bodyLines
        return ordered.firstOrNull { it.length >= 6 }?.take(110)
            ?: ordered.firstOrNull()?.take(110)
    }

    private fun sanitizeLine(line: String): String {
        var cleaned = line
            .replace(URL_REGEX, " ")
            .replace(MESSAGE_COUNT_SUFFIX_REGEX, " ")
            .replace(MRP_REGEX, " ")
            .replace(DISCOUNT_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        cleaned = cleaned.replace(LEADING_SYMBOLS_REGEX, "")
        cleaned = cleaned.replace(HYPE_PREFIX_REGEX, "")
        cleaned = cleaned.replace(TRAILING_PRICE_CLAUSE_REGEX, "")
        cleaned = cleaned.replace(HYPE_SUFFIX_REGEX, "")
        cleaned = cleaned.replace(LEADING_SYMBOLS_REGEX, "")
        cleaned = cleaned.replace(GENERIC_INR_REGEX, " ")
        cleaned = cleaned.replace(Regex("""\s*[|•]+\s*$"""), "")
        cleaned = cleaned.replace(Regex("""^\s*[|•\-:]+\s*"""), "")
        return cleaned.replace(Regex("""\s+"""), " ").trim(',', ' ', '.', '!', '|', '-', ':')
    }

    private fun detectBrand(text: String): String? =
        KNOWN_BRANDS.firstOrNull { brand ->
            val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(brand)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
            pattern.containsMatchIn(text)
        }?.let { if (it.equals("Levis", ignoreCase = true)) "Levi's" else it }

    private fun detectRetailerFromText(text: String): String? {
        val lower = text.lowercase()
        return when {
            lower.contains("myntra") -> "Myntra"
            lower.contains("flipkart") -> "Flipkart"
            lower.contains("amazon") -> "Amazon India"
            lower.contains("decathlon") -> "Decathlon India"
            lower.contains("ajio") -> "Ajio"
            else -> null
        }
    }

    private fun detectCategory(text: String): String? {
        val lower = text.lowercase()
        return when {
            listOf(
                "face wash", "facewash", "cleanser", "moisturizer", "moisturiser",
                "sunscreen", "spf", "serum", "toner", "exfoliator", "niacinamide",
                "salicylic", "retinol", "hyaluronic", "glycolic", "benzoyl", "azelaic",
                "adapalene", "skincare", "skin care", "lip balm", "eye cream",
                "face cream", "night cream", "day cream", "barrier cream", "repair cream",
                "acne", "pimple", "dandruff", "ketoconazole", "minoxidil",
                "shampoo", "conditioner", "hair oil", "hair serum", "hair wax", "hair clay",
                "pomade", "body wash", "shower gel", "bath soap", "beard", "trimmer",
                "razor", "shaving", "shave", "aftershave", "deodorant", "deo", "perfume",
                "cologne", "edp", "edt", "fragrance", "roll on", "roll-on", "body lotion"
            ).any { containsWord(lower, it) } -> "Grooming"
            listOf("t-shirt", "tshirt", "tee", "polo", "shirt", "oxford", "flannel", "kurta").any { containsWord(lower, it) } -> "Topwear"
            listOf("sweatpant", "jogger", "trackpant", "track pant", "trouser", "pant", "pants", "chino", "jeans", "denim", "cargo", "short", "shorts", "lower").any { containsWord(lower, it) } -> "Bottomwear"
            listOf("jacket", "hoodie", "sweatshirt", "blazer", "coat", "sweater", "cardigan", "windcheater", "pullover", "overshirt").any { containsWord(lower, it) } -> "Outerwear"
            listOf("shoe", "shoes", "sneaker", "loafer", "boot", "sandal", "slider", "slipper", "derby", "brogue").any { containsWord(lower, it) } -> "Footwear"
            listOf("bottle", "flask", "sipper", "backpack", "bag", "watch", "wallet", "belt", "sunglass", "sunglasses", "cap", "tie").any { containsWord(lower, it) } -> "Accessories"
            else -> null
        }
    }

    private fun containsWord(text: String, word: String): Boolean =
        Regex("""(?<![\p{L}\p{N}])${Regex.escape(word)}(?![\p{L}\p{N}])""").containsMatchIn(text)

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
}
