package com.example.scout.domain.learning

import com.example.scout.domain.extraction.DealEntities
import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
import com.example.scout.domain.taxonomy.TaxonomyNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DealPayloadSanitizerTest {

    @Test
    fun scrubText_removesPiiUrlsCodesPhonesEmailsAndGreetings() {
        val dirty = "Hi Mayank, order #AB12345 OTP: 482910 call +91 9876543210 " +
            "or email test.user@example.com @myhandle https://secret.example/x?a=1 Nike Slim Shirt"
        val cleaned = DealPayloadSanitizer.scrubText(dirty)
        assertFalse(cleaned.contains("Mayank"))
        assertFalse(cleaned.contains("AB12345"))
        assertFalse(cleaned.contains("482910"))
        assertFalse(cleaned.contains("9876543210"))
        assertFalse(cleaned.contains("example.com"))
        assertFalse(cleaned.contains("@myhandle"))
        assertFalse(cleaned.contains("https://"))
        assertTrue(cleaned.contains("Nike Slim Shirt"))
    }

    @Test
    fun exactRequestHash_changesWhenSummaryOrPriceChanges() {
        val base = DealPayloadSanitizer.buildPayload(
            fingerprint = "fp-1",
            candidateTitle = "Roadster Navy Linen Shirt",
            enrichment = ExtractedProduct(
                dealId = "d1",
                title = "Roadster Navy Linen Shirt",
                sellingPriceInr = 999.0,
                source = ExtractionSource.OPEN_GRAPH,
                confidence = ExtractionConfidence.MEDIUM,
                provenance = "og",
                extractedAtEpochMillis = 1L
            ),
            entities = DealEntities(
                brand = "Roadster",
                taxonomy = TaxonomyNode(
                    domain = ProductDomain.FASHION,
                    group = "Men's Fashion",
                    subcategory = "Shirts",
                    genderHint = DealGender.MEN,
                    isAllowedByDefault = true
                ),
                gender = DealGender.MEN
            )
        )
        val h1 = DealPayloadSanitizer.exactRequestHash(base, "Liked brands: Nike")
        val h2 = DealPayloadSanitizer.exactRequestHash(base, "Liked brands: Roadster")
        val h3 = DealPayloadSanitizer.exactRequestHash(base.copy(sellingPriceInr = 799.0), "Liked brands: Nike")
        assertNotEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun tagCacheKey_isOrderIndependentAndIgnoresStopWords() {
        val a = SanitizedDealPayload(fingerprint = "fp1", title = "The Nike Running Shoes for Men", brand = "Nike")
        val b = SanitizedDealPayload(fingerprint = "fp2", title = "Men Shoes Running Nike", brand = "Nike")
        assertEquals(DealPayloadSanitizer.tagCacheKey(a), DealPayloadSanitizer.tagCacheKey(b))
    }
}
