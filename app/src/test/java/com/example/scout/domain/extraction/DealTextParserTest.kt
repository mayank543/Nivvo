package com.example.scout.domain.extraction

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.RawDealInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DealTextParserTest {

    @Test
    fun parse_extractsSellingPriceMrpComputedDiscountAndRetailer() {
        val deal = RawDealInput(
            id = "d1",
            source = DealSource.NOTIFICATION,
            rawText = "Nike Dri-FIT Shorts @ ₹899 MRP ₹1,795 https://www.flipkart.com/p/123",
            extractedUrl = "https://www.flipkart.com/p/123",
            normalizedUrl = "https://www.flipkart.com/p/123",
            fingerprint = "fp1",
            receivedAtEpochMillis = 100L
        )
        val product = DealTextParser.parse(deal, nowEpochMillis = 200L)
        assertNotNull(product)
        assertEquals(899.0, product?.sellingPriceInr ?: 0.0, 0.01)
        assertEquals(1795.0, product?.mrpInr ?: 0.0, 0.01)
        assertEquals(50, product?.advertisedDiscountPercent)
        assertEquals("Flipkart", product?.retailer)
        assertEquals("Nike", product?.brand)
        assertEquals("Bottomwear", product?.category)
        assertEquals(ExtractionConfidence.MEDIUM, product?.confidence)
    }

    @Test
    fun parse_stripsPromoHypeAndEmojisForCleanProductTitle() {
        val deal = RawDealInput(
            id = "d-hype",
            source = DealSource.NOTIFICATION,
            rawText = "🔥 LOOT!! Flat 55% off | U.S. Polo Assn. Men Solid Polo T-shirt @ ₹799 Grab now! https://www.myntra.com/tshirt/1",
            extractedUrl = "https://www.myntra.com/tshirt/1",
            normalizedUrl = "https://www.myntra.com/tshirt/1",
            fingerprint = "fp-hype",
            receivedAtEpochMillis = 100L
        )
        val product = DealTextParser.parse(deal, nowEpochMillis = 200L)
        assertNotNull(product)
        assertEquals("U.S. Polo Assn.", product?.brand)
        assertEquals("Topwear", product?.category)
        assertEquals("Myntra", product?.retailer)
        val title = product?.title.orEmpty()
        assertTrue(title.contains("Polo T-shirt", ignoreCase = true))
        assertFalse(title.contains("LOOT", ignoreCase = true))
        assertFalse(title.contains("Grab now", ignoreCase = true))
        assertFalse(title.contains("http"))
    }

    @Test
    fun parse_doesNotInventMissingPrice() {
        val deal = RawDealInput(
            id = "d2",
            source = DealSource.NOTIFICATION,
            rawText = "Check out lightweight everyday jacket 40% off https://www.decathlon.in/p/jacket",
            extractedUrl = "https://www.decathlon.in/p/jacket",
            normalizedUrl = "https://www.decathlon.in/p/jacket",
            fingerprint = "fp2",
            receivedAtEpochMillis = 100L
        )
        val product = DealTextParser.parse(deal, nowEpochMillis = 200L)
        assertNotNull(product)
        assertNull(product?.sellingPriceInr)
        assertNull(product?.mrpInr)
        assertEquals(40, product?.advertisedDiscountPercent)
        assertEquals("Decathlon India", product?.retailer)
        assertEquals("Outerwear", product?.category)
        assertEquals(ExtractionConfidence.LOW, product?.confidence)
    }

    @Test
    fun parse_handlesRsAndInrFormats() {
        val deal = RawDealInput(
            id = "d3",
            source = DealSource.MANUAL,
            rawText = "Steel water bottle Rs. 649 (was INR 1,299)",
            fingerprint = "fp3",
            receivedAtEpochMillis = 100L
        )
        val product = DealTextParser.parse(deal, nowEpochMillis = 200L)
        assertEquals(649.0, product?.sellingPriceInr ?: 0.0, 0.01)
        assertEquals(1299.0, product?.mrpInr ?: 0.0, 0.01)
        assertEquals(50, product?.advertisedDiscountPercent)
        assertEquals("Accessories", product?.category)
    }

    @Test
    fun parse_skipsTelegramChannelNameAndUsesBodyProductName() {
        val deal = RawDealInput(
            id = "d-channel",
            source = DealSource.NOTIFICATION,
            rawTitle = "Crazy Deals (2 new messages)",
            rawText = "Bajaj 15L Geyser @ ₹190 https://amzn.in/d/abc123",
            extractedUrl = "https://amzn.in/d/abc123",
            normalizedUrl = "https://amzn.in/d/abc123",
            fingerprint = "fp-channel",
            receivedAtEpochMillis = 100L
        )
        val product = DealTextParser.parse(deal, nowEpochMillis = 200L)
        assertNotNull(product)
        assertEquals("Bajaj 15L Geyser", product?.title)
        assertEquals(190.0, product?.sellingPriceInr ?: 0.0, 0.01)
    }

    @Test
    fun isGenericOrChannelTitle_identifiesChannelAndRetailerTitles() {
        assertTrue(DealTextParser.isGenericOrChannelTitle("Crazy Deals"))
        assertTrue(DealTextParser.isGenericOrChannelTitle("🔥 Loot Deals India (3 messages)"))
        assertTrue(DealTextParser.isGenericOrChannelTitle("Myntra"))
        assertTrue(DealTextParser.isGenericOrChannelTitle("  "))
        assertFalse(DealTextParser.isGenericOrChannelTitle("HRX Black Running Shorts"))
    }

    @Test
    fun parse_detectsGroomingCategoryAndDermatologistBrand() {
        val deal = RawDealInput(
            id = "d-groom",
            source = DealSource.NOTIFICATION,
            rawText = "Minimalist 2% Salicylic Acid Face Wash @ ₹269 MRP ₹299 https://www.myntra.com/face-wash/1",
            extractedUrl = "https://www.myntra.com/face-wash/1",
            normalizedUrl = "https://www.myntra.com/face-wash/1",
            fingerprint = "fp-groom",
            receivedAtEpochMillis = 100L
        )
        val product = DealTextParser.parse(deal, nowEpochMillis = 200L)
        assertNotNull(product)
        assertEquals("Minimalist", product?.brand)
        assertEquals("Grooming", product?.category)
        assertEquals(269.0, product?.sellingPriceInr ?: 0.0, 0.01)
    }
}
