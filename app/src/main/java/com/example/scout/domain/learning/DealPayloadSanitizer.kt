package com.example.scout.domain.learning

import com.example.scout.domain.extraction.DealEntities
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
import java.security.MessageDigest

/**
 * Ensures NO raw notification content, personal identifiers, phone numbers, emails,
 * OTPs/promo codes, URLs, or account IDs ever leave the device.
 */
object DealPayloadSanitizer {

    private val URL_REGEX = Regex("""https?://\S+|www\.\S+""", RegexOption.IGNORE_CASE)
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val HANDLE_REGEX = Regex("""@[A-Za-z0-9_.]+""")
    private val PHONE_REGEX = Regex("""\+?\d[\d\s\-()]{8,}\d""")
    private val OTP_OR_CODE_REGEX = Regex(
        """\b(?:otp|code|pin|cvv|order\s*(?:id)?|ref(?:erence)?|acct|account|txn|upi|coupon)(?:\s*[:#=-]+\s*|\s+#?)[A-Za-z0-9-]{3,20}\b""",
        RegexOption.IGNORE_CASE
    )
    private val LONG_DIGIT_REGEX = Regex("""\b\d{6,}\b""")
    private val GREETING_NAME_REGEX = Regex(
        """\b(?i:hi|hey|hello|dear)\s+[A-Z][a-z]{1,20}\b,?"""
    )
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val TOKEN_SPLIT_REGEX = Regex("""[^\p{L}\p{N}]+""")
    private val TAG_STOP_WORDS = setOf(
        "the", "and", "for", "with", "off", "flat", "upto", "sale", "deal", "new", "mrp", "rs", "inr"
    )

    /**
     * Constructs a structured payload from extracted fields ONLY.
     * Intentionally does NOT accept raw notification body text.
     */
    fun buildPayload(
        fingerprint: String,
        candidateTitle: String?,
        enrichment: ExtractedProduct?,
        entities: DealEntities?
    ): SanitizedDealPayload {
        val rawTitle = enrichment?.title?.takeIf { it.isNotBlank() }
            ?: candidateTitle?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(entities?.brand, entities?.taxonomy?.subcategory).joinToString(" ")
        val cleanTitle = scrubText(rawTitle).ifBlank { "Apparel item" }.take(120)

        val category = entities?.taxonomy
            ?.takeIf { it.domain != ProductDomain.UNKNOWN }
            ?.path
            ?: enrichment?.category?.let(::scrubText)?.takeIf { it.isNotBlank() }
        val gender = entities?.gender
            ?.takeIf { it != DealGender.UNKNOWN }
            ?.label
        val brand = (entities?.brand ?: enrichment?.brand)
            ?.let(::scrubText)
            ?.takeIf { it.isNotBlank() }
            ?.take(48)
        val retailer = (enrichment?.retailer ?: entities?.retailer)
            ?.let(::scrubText)
            ?.takeIf { it.isNotBlank() }
            ?.take(48)

        return SanitizedDealPayload(
            fingerprint = fingerprint,
            title = cleanTitle,
            brand = brand,
            category = category,
            gender = gender,
            retailer = retailer,
            sellingPriceInr = enrichment?.sellingPriceInr ?: entities?.sellingPriceInr,
            mrpInr = enrichment?.mrpInr ?: entities?.mrpInr,
            discountPercent = enrichment?.advertisedDiscountPercent ?: entities?.discountPercent,
            materials = entities?.materials?.take(4).orEmpty(),
            attributes = entities?.attributes?.take(4).orEmpty(),
            saleType = entities?.saleType?.let(::scrubText)?.takeIf { it.isNotBlank() }
        )
    }

    fun scrubText(input: String): String =
        input
            .replace(URL_REGEX, " ")
            .replace(EMAIL_REGEX, " ")
            .replace(OTP_OR_CODE_REGEX, " ")
            .replace(PHONE_REGEX, " ")
            .replace(LONG_DIGIT_REGEX, " ")
            .replace(GREETING_NAME_REGEX, " ")
            .replace(HANDLE_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

    /**
     * Exact cache key for verdict reuse. Changes if either the preference summary or the
     * sanitized deal fields change.
     */
    fun exactRequestHash(payload: SanitizedDealPayload, preferenceSummary: String): String {
        val canonical = buildString {
            append("v1|")
            append(preferenceSummary.trim().lowercase()).append('|')
            append(payload.fingerprint).append('|')
            append(payload.title.lowercase()).append('|')
            append(payload.brand.orEmpty().lowercase()).append('|')
            append(payload.category.orEmpty().lowercase()).append('|')
            append(payload.gender.orEmpty().lowercase()).append('|')
            append(payload.sellingPriceInr ?: "").append('|')
            append(payload.mrpInr ?: "").append('|')
            append(payload.discountPercent ?: "").append('|')
            append(payload.materials.joinToString(",")).append('|')
            append(payload.attributes.joinToString(","))
        }
        return sha256Hex(canonical)
    }

    /**
     * Fuzzy key for TAG-ONLY reuse (brand/category/gender/style tags).
     * Never used to reuse like/dislike verdicts.
     */
    fun tagCacheKey(payload: SanitizedDealPayload): String {
        val tokens = listOfNotNull(payload.brand, payload.title)
            .joinToString(" ")
            .lowercase()
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.length >= 3 && it !in TAG_STOP_WORDS }
            .distinct()
            .sorted()
            .take(8)
        return tokens.joinToString("_").ifEmpty { payload.fingerprint.take(16) }
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append("0123456789abcdef"[v ushr 4])
            out.append("0123456789abcdef"[v and 0x0F])
        }
        return out.toString()
    }
}
