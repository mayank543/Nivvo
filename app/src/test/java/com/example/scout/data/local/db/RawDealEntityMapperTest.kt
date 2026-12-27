package com.example.scout.data.local.db

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput
import org.junit.Assert.assertEquals
import org.junit.Test

class RawDealEntityMapperTest {

    @Test
    fun entityRoundTrip_preservesAllFields() {
        val domain = RawDealInput(
            id = "deal-1",
            source = DealSource.SHARE_SHEET,
            sourcePackage = "org.telegram.messenger",
            rawTitle = "Shorts deal",
            rawText = "Check https://www.flipkart.com/p/123?pid=XYZ",
            extractedUrl = "https://www.flipkart.com/p/123?pid=XYZ",
            normalizedUrl = "https://www.flipkart.com/p/123?pid=XYZ",
            fingerprint = "deadbeef",
            receivedAtEpochMillis = 123_456L
        )
        assertEquals(domain, domain.toEntity().toDomain())
    }

    @Test
    fun dealSourceConverter_unknownValueFallsBackToManual() {
        val converters = RoomConverters()
        assertEquals(DealSource.MANUAL, converters.decodeDealSource("UNKNOWN"))
        assertEquals("NOTIFICATION", converters.encodeDealSource(DealSource.NOTIFICATION))
    }
}
