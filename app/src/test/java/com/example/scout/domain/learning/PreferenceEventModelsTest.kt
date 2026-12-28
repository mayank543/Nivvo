package com.example.scout.domain.learning

import com.example.scout.data.repository.InMemoryPreferenceEventRepository
import com.example.scout.domain.extraction.DealEntities
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
import com.example.scout.domain.taxonomy.TaxonomyNode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenceEventModelsTest {

    @Test
    fun create_assignsExpectedStrengthScopeAndStructuredMetadata() {
        val entities = DealEntities(
            brand = "Nike",
            taxonomy = TaxonomyNode(
                domain = ProductDomain.FASHION,
                group = "Men's Fashion",
                subcategory = "T-Shirts",
                genderHint = DealGender.MEN,
                isAllowedByDefault = true
            ),
            gender = DealGender.MEN,
            retailer = "Myntra",
            saleType = "Flash sale",
            sellingPriceInr = 899.0,
            discountPercent = 45
        )

        val event = PreferenceEventFactory.create(
            itemId = "d1",
            fingerprint = "fp-1",
            eventType = PreferenceEventType.THUMBS_UP,
            entities = entities,
            title = "Dri-FIT \"Running\" Tee",
            rankAtEvent = 2,
            baselineRankAtEvent = 2,
            nowEpochMillis = 1000L
        )

        assertEquals(SignalStrength.STRONG, event.signalStrength)
        assertEquals(IntentScope.TASTE, event.intentScope)
        assertEquals(2, event.rankAtEvent)
        assertEquals(2, event.baselineRankAtEvent)
        assertTrue(event.metadataJson.contains("\"brand\":\"Nike\""))
        assertTrue(event.metadataJson.contains("\"priceBand\":\"500_999\""))
        assertTrue(event.metadataJson.contains("\"discountBand\":\"40_59\""))
        assertTrue(event.metadataJson.contains("Dri-FIT \\\"Running\\\" Tee"))

        val ignore = PreferenceEventFactory.create(
            itemId = "d1",
            fingerprint = "fp-1",
            eventType = PreferenceEventType.IGNORE,
            entities = entities,
            nowEpochMillis = 2000L
        )
        assertEquals(SignalStrength.WEAK, ignore.signalStrength)
    }

    @Test
    fun repository_recordIfAbsentPreventsDuplicateIgnoreAndSupportsDelete() = runBlocking {
        val repo = InMemoryPreferenceEventRepository()
        val first = PreferenceEventFactory.create(
            itemId = "d1",
            fingerprint = "fp-1",
            eventType = PreferenceEventType.IGNORE,
            entities = null,
            nowEpochMillis = 100L
        )
        val duplicate = PreferenceEventFactory.create(
            itemId = "d1",
            fingerprint = "fp-1",
            eventType = PreferenceEventType.IGNORE,
            entities = null,
            nowEpochMillis = 200L
        )

        assertTrue(repo.recordIfAbsent(first))
        assertFalse(repo.recordIfAbsent(duplicate))
        assertEquals(1, repo.observeRecent().first().size)

        repo.deleteById(first.id)
        assertEquals(0, repo.observeRecent().first().size)
    }
}
