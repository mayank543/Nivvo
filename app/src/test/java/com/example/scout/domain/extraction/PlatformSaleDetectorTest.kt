package com.example.scout.domain.extraction

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformSaleDetectorTest {

    private val now = 1_766_880_000_000L

    @Test
    fun detect_telegramMyntraSale_extractsPlatformDiscountWindowAndUrl() {
        val deal = RawDealInput(
            id = "s1",
            source = DealSource.NOTIFICATION,
            rawTitle = "Crazy Deals (3 new messages)",
            rawText = "🔥 Myntra End of Reason Sale is LIVE — Up to 75% off till 31 Dec https://www.myntra.com/eors",
            extractedUrl = "https://www.myntra.com/eors",
            normalizedUrl = "https://www.myntra.com/eors",
            fingerprint = "fp-s1",
            receivedAtEpochMillis = now - 600_000L
        )
        val sale = PlatformSaleDetector.detect(deal, enrichment = null)
        assertNotNull(sale)
        assertEquals("Myntra", sale?.platform)
        assertEquals(75, sale?.discountPercent)
        assertEquals("Up to 75% off", sale?.discountLabel)
        assertTrue(sale?.timeWindow?.contains("31 Dec", ignoreCase = true) == true)
        assertEquals("myntra.com", sale?.linkHost)
        assertEquals("https://www.myntra.com/eors", sale?.url)
    }

    @Test
    fun detect_rangeDiscountAndFlipkartShortLink_parsesMaxDiscount() {
        val deal = RawDealInput(
            id = "s2",
            source = DealSource.NOTIFICATION,
            rawText = "Flipkart Fashion Sale Flat 60-80% off today only https://fkrt.it/abc123",
            extractedUrl = "https://fkrt.it/abc123",
            normalizedUrl = "https://fkrt.it/abc123",
            fingerprint = "fp-s2",
            receivedAtEpochMillis = now - 100_000L
        )
        val sale = PlatformSaleDetector.detect(deal, enrichment = null)
        assertNotNull(sale)
        assertEquals("Flipkart", sale?.platform)
        assertEquals(80, sale?.discountPercent)
        assertEquals("Flat 60–80% off", sale?.discountLabel)
        assertEquals("Today only", sale?.timeWindow)
    }

    @Test
    fun detect_specificProductWithPrice_staysProductCardNotPlatformSale() {
        val deal = RawDealInput(
            id = "p1",
            source = DealSource.NOTIFICATION,
            rawText = "Nike Dri-FIT Running Shorts @ ₹899 Flat 50% off https://www.myntra.com/shorts/1",
            extractedUrl = "https://www.myntra.com/shorts/1",
            normalizedUrl = "https://www.myntra.com/shorts/1",
            fingerprint = "fp-p1",
            receivedAtEpochMillis = now
        )
        assertNull(PlatformSaleDetector.detect(deal, enrichment = null))
    }

    @Test
    fun detect_excludedGroceryOrApplianceSale_returnsNull() {
        val grocery = RawDealInput(
            id = "g1",
            source = DealSource.NOTIFICATION,
            rawText = "Flipkart Grocery Sale up to 60% off https://fkrt.it/grocery",
            extractedUrl = "https://fkrt.it/grocery",
            fingerprint = "fp-g1",
            receivedAtEpochMillis = now
        )
        assertNull(PlatformSaleDetector.detect(grocery, enrichment = null))

        val clovia = RawDealInput(
            id = "w1",
            source = DealSource.NOTIFICATION,
            rawText = "Myntra Clovia Women's Clothing Sale up to 70% off https://www.myntra.com/clovia",
            extractedUrl = "https://www.myntra.com/clovia",
            fingerprint = "fp-w1",
            receivedAtEpochMillis = now
        )
        assertNull(PlatformSaleDetector.detect(clovia, enrichment = null))
    }

    @Test
    fun groupActiveSales_deduplicatesByPlatformAndDropsStale() {
        val olderMyntra = PlatformSale(
            id = "sale:1",
            platform = "Myntra",
            headline = "End of Reason Sale",
            discountPercent = 60,
            discountLabel = "Up to 60% off",
            timeWindow = "Live now",
            url = "https://www.myntra.com/old",
            linkHost = "myntra.com",
            lastSeenEpochMillis = now - 3_600_000L,
            sourceDealIds = listOf("1")
        )
        val newerMyntra = PlatformSale(
            id = "sale:2",
            platform = "Myntra",
            headline = "End of Reason Sale",
            discountPercent = 75,
            discountLabel = "Up to 75% off",
            timeWindow = "Ends midnight",
            url = "https://www.myntra.com/new",
            linkHost = "myntra.com",
            lastSeenEpochMillis = now - 60_000L,
            sourceDealIds = listOf("2")
        )
        val staleAjio = PlatformSale(
            id = "sale:3",
            platform = "Ajio",
            headline = "Mega Sale",
            discountPercent = 80,
            discountLabel = "Up to 80% off",
            url = "https://www.ajio.com",
            linkHost = "ajio.com",
            lastSeenEpochMillis = now - (PlatformSaleDetector.DEFAULT_MAX_AGE_MILLIS + 60_000L),
            sourceDealIds = listOf("3")
        )

        val grouped = PlatformSaleDetector.groupActiveSales(
            sales = listOf(olderMyntra, newerMyntra, staleAjio),
            nowEpochMillis = now
        )
        assertEquals(1, grouped.size)
        val myntra = grouped.first()
        assertEquals("Myntra", myntra.platform)
        assertEquals(75, myntra.discountPercent)
        assertEquals("Ends midnight", myntra.timeWindow)
        assertEquals("https://www.myntra.com/new", myntra.url)
        assertEquals(2, myntra.updateCount)
        assertEquals(listOf("2", "1"), myntra.sourceDealIds)
    }

    @Test
    fun detect_extractsTargetCategoryFromExplicitOnPhraseAndFallback() {
        val kurtas = RawDealInput(
            id = "k1",
            source = DealSource.NOTIFICATION,
            rawText = "Amazon India: Up to 92% off on Men's Kurtas till midnight https://amzn.in/kurtas",
            extractedUrl = "https://amzn.in/kurtas",
            fingerprint = "fp-k1",
            receivedAtEpochMillis = now
        )
        val kurtaSale = PlatformSaleDetector.detect(kurtas, enrichment = null)
        assertNotNull(kurtaSale)
        assertEquals("Amazon India", kurtaSale?.platform)
        assertEquals(92, kurtaSale?.discountPercent)
        assertEquals("Men's Kurtas", kurtaSale?.targetCategory)

        val fallback = RawDealInput(
            id = "k2",
            source = DealSource.NOTIFICATION,
            rawText = "Myntra Running Shoes Mega Sale Flat 60% off https://www.myntra.com/shoes",
            extractedUrl = "https://www.myntra.com/shoes",
            fingerprint = "fp-k2",
            receivedAtEpochMillis = now
        )
        val shoesSale = PlatformSaleDetector.detect(fallback, enrichment = null)
        assertNotNull(shoesSale)
        assertEquals("Running Shoes", shoesSale?.targetCategory)
    }
}
