package com.example.scout.domain.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmJsonCodecTest {

    @Test
    fun parseAndValidateBatchResponse_acceptsValidFencedJsonAndDropsInvalidEntries() {
        val raw = """
            ```json
            {"items":[
              {"fp":"fp-1","score":78,"confidence":0.82,"reason":"Matches liked minimalist linen shirts","brand":"Roadster","category":"Fashion > Men's Fashion > Shirts","gender":"Men's","tags":["linen","minimal"]},
              {"fp":"fp-unknown","score":90,"confidence":0.9,"reason":"Should be dropped"},
              {"fp":"fp-bad-score","score":150,"confidence":0.5,"reason":"Out of range"},
              {"fp":"fp-bad-conf","score":50,"confidence":1.4,"reason":"Out of range"},
              {"fp":"fp-1","score":10,"confidence":0.2,"reason":"Duplicate fp dropped"}
            ]}
            ```
        """.trimIndent()

        val parsed = LlmJsonCodec.parseAndValidateBatchResponse(
            rawOutput = raw,
            allowedFingerprints = setOf("fp-1", "fp-bad-score", "fp-bad-conf")
        )
        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals("fp-1", item.fingerprint)
        assertEquals(78.0, item.score, 0.001)
        assertEquals(0.82, item.confidence, 0.001)
        assertEquals("Roadster", item.brand)
        assertEquals(listOf("linen", "minimal"), item.styleTags)
    }

    @Test
    fun singleCacheEntry_roundTripsCleanly() {
        val original = LlmBatchItemResult(
            fingerprint = "fp-9",
            score = 64.5,
            confidence = 0.71,
            reason = "Good everyday cotton shirt price",
            brand = "Uniqlo",
            category = "Shirts",
            gender = "Men's",
            styleTags = listOf("cotton", "casual")
        )
        val json = LlmJsonCodec.encodeSingleCacheEntry(original)
        val decoded = LlmJsonCodec.decodeSingleCacheEntry(json)
        assertEquals(original, decoded)
    }

    @Test
    fun malformedJson_returnsEmptyList() {
        val parsed = LlmJsonCodec.parseAndValidateBatchResponse("not json at all", setOf("fp-1"))
        assertTrue(parsed.isEmpty())
    }
}
