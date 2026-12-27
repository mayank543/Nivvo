package com.example.scout.domain.dedup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DealFingerprinterTest {

    @Test
    fun extractFirstUrl_trimsTrailingPunctuation() {
        val extracted = DealFingerprinter.extractFirstUrl(
            "Check this deal (https://www.flipkart.com/item/p/123?pid=ABC&utm_source=tg)!"
        )
        assertEquals(
            "https://www.flipkart.com/item/p/123?pid=ABC&utm_source=tg",
            extracted?.rawUrl
        )
        assertEquals(
            "https://www.flipkart.com/item/p/123?pid=ABC",
            extracted?.normalizedUrl
        )
    }

    @Test
    fun normalizeUrl_stripsTrackingParamsSortsQueryAndNormalizesCase() {
        val first = DealFingerprinter.normalizeUrl(
            "HTTPS://WWW.Amazon.in/dp/B001/?tag=abc-21&utm_campaign=x&color=black&size=m#reviews"
        )
        val second = DealFingerprinter.normalizeUrl(
            "https://www.amazon.in/dp/B001?size=m&color=black&ref_=sr_1_1&fbclid=999"
        )
        assertEquals("https://www.amazon.in/dp/B001?color=black&size=m", first)
        assertEquals(first, second)
    }

    @Test
    fun computeFingerprint_sameNormalizedUrlMatchesAcrossDifferentText() {
        val fp1 = DealFingerprinter.computeFingerprint(
            normalizedUrl = "https://www.decathlon.in/p/123",
            rawTitle = "Shorts offer",
            rawText = "50% off right now"
        )
        val fp2 = DealFingerprinter.computeFingerprint(
            normalizedUrl = "https://www.decathlon.in/p/123",
            rawTitle = "Different title",
            rawText = "Reposted in another channel"
        )
        assertEquals(fp1, fp2)
    }

    @Test
    fun computeFingerprint_withoutUrl_normalizesWhitespaceAndCase() {
        val fp1 = DealFingerprinter.computeFingerprint(null, "Deal", "Nike   Shorts\n40% off")
        val fp2 = DealFingerprinter.computeFingerprint(null, "deal", "nike shorts 40% off")
        val fp3 = DealFingerprinter.computeFingerprint(null, "deal", "adidas shorts 40% off")
        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fp3)
    }

    @Test
    fun displayHost_removesWwwPrefixAndHandlesNull() {
        assertEquals("decathlon.in", DealFingerprinter.displayHost("https://www.decathlon.in/p/123"))
        assertEquals("amzn.in", DealFingerprinter.displayHost("https://amzn.in/d/xyz"))
        assertNull(DealFingerprinter.displayHost(null))
    }

    @Test
    fun extractFirstUrl_ignoresNonHttpLinks() {
        assertNull(DealFingerprinter.extractFirstUrl("No link here, or ftp://example.com/file"))
    }
}
