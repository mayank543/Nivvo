package com.example.scout.domain.extraction

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.RawDealInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(ExtractionConfidence.MEDIUM, product?.confidence)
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
    }
}
