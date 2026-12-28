package com.example.scout.domain.extraction

import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.taxonomy.DealGender
import com.example.scout.domain.taxonomy.ProductDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DealEntityExtractorTest {

    @Test
    fun normalizesCommonBrandAliases() {
        assertEquals("U.S. Polo Assn.", DealEntityExtractor.extractBrand("USPA Men Slim Fit Shirt"))
        assertEquals("The Derma Co", DealEntityExtractor.extractBrand("Derma Co 10% Niacinamide Serum"))
        assertEquals("Bombay Shaving Company", DealEntityExtractor.extractBrand("BSC Charcoal Face Wash"))
        assertEquals("Levi's", DealEntityExtractor.extractBrand("Levis 511 Denim Jeans"))
        assertEquals("Adidas", DealEntityExtractor.extractBrand("Adidas Originals Sneakers"))
    }

    @Test
    fun extractsStructuredEntitiesFromTelegramDeal() {
        val deal = RawDealInput(
            id = "e1",
            source = DealSource.NOTIFICATION,
            rawTitle = "Crazy Deals",
            rawText = "LOOT!! Nike Men's Slim Fit Dri-FIT Breathable Running T-Shirt on Myntra https://www.myntra.com/tee/1",
            extractedUrl = "https://www.myntra.com/tee/1",
            fingerprint = "fp-e1",
            receivedAtEpochMillis = 100L
        )
        val entities = DealEntityExtractor.extract(deal, enrichment = null)
        assertEquals("Nike", entities.brand)
        assertEquals(ProductDomain.FASHION, entities.taxonomy.domain)
        assertEquals("T-Shirts", entities.taxonomy.subcategory)
        assertEquals(DealGender.MEN, entities.gender)
        assertEquals("Myntra", entities.retailer)
        assertEquals("Loot deal", entities.saleType)
        assertTrue(entities.materials.contains("Dri-FIT"))
        assertTrue(entities.attributes.contains("Slim fit"))
        assertTrue(entities.attributes.contains("Breathable"))
    }
}
