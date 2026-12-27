package com.example.scout.data.local.db

import com.example.scout.domain.model.ExtractedProduct
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import org.junit.Assert.assertEquals
import org.junit.Test

class DealEnrichmentEntityMapperTest {

    @Test
    fun entityRoundTrip_preservesAllFields() {
        val domain = ExtractedProduct(
            dealId = "deal-1",
            title = "Kalenji Shorts",
            brand = "Decathlon",
            category = "Running",
            description = "Lightweight black shorts",
            sellingPriceInr = 699.0,
            mrpInr = 1299.0,
            advertisedDiscountPercent = 46,
            retailer = "Decathlon India",
            imageUrl = "https://www.decathlon.in/img/1.jpg",
            canonicalUrl = "https://www.decathlon.in/p/123",
            source = ExtractionSource.JSON_LD,
            confidence = ExtractionConfidence.HIGH,
            provenance = "JSON-LD product schema",
            extractedAtEpochMillis = 1_000L
        )
        assertEquals(domain, domain.toEntity().toDomain())
    }

    @Test
    fun extractionConverters_unknownValuesFallbackSafely() {
        val converters = RoomConverters()
        assertEquals(ExtractionSource.TEXT_HEURISTIC, converters.decodeExtractionSource("BAD"))
        assertEquals(ExtractionConfidence.LOW, converters.decodeExtractionConfidence("BAD"))
    }
}
