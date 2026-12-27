package com.example.scout.domain.extraction

import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HtmlMetadataExtractorTest {

    @Test
    fun extract_jsonLdGraphProduct_extractsHighConfidenceDetails() {
        val html = """
            <html><head>
            <script type="application/ld+json">
            {
              "@context": "https://schema.org",
              "@graph": [
                {"@type": "BreadcrumbList", "name": "Home"},
                {
                  "@type": "Product",
                  "name": "Kalenji Run 100 Shorts",
                  "brand": {"@type": "Brand", "name": "Decathlon"},
                  "category": "Running",
                  "image": ["https://www.decathlon.in/img/1.jpg"],
                  "offers": {
                    "@type": "Offer",
                    "priceCurrency": "INR",
                    "price": "599",
                    "priceSpecification": [
                      {"@type": "UnitPriceSpecification", "priceType": "https://schema.org/ListPrice", "price": "999"}
                    ]
                  }
                }
              ]
            }
            </script>
            </head></html>
        """.trimIndent()

        val product = HtmlMetadataExtractor.extract(
            dealId = "d1",
            html = html,
            pageUrl = "https://www.decathlon.in/p/kalenji-100?utm_source=tg",
            nowEpochMillis = 500L
        )
        assertNotNull(product)
        assertEquals("Kalenji Run 100 Shorts", product?.title)
        assertEquals("Decathlon", product?.brand)
        assertEquals(599.0, product?.sellingPriceInr ?: 0.0, 0.01)
        assertEquals(999.0, product?.mrpInr ?: 0.0, 0.01)
        assertEquals(40, product?.advertisedDiscountPercent)
        assertEquals("Decathlon India", product?.retailer)
        assertEquals(ExtractionSource.JSON_LD, product?.source)
        assertEquals(ExtractionConfidence.HIGH, product?.confidence)
        assertEquals("https://www.decathlon.in/p/kalenji-100", product?.canonicalUrl)
    }

    @Test
    fun extract_malformedJsonLd_fallsBackToOpenGraph() {
        val html = """
            <html><head>
            <script type="application/ld+json">{ bad json }</script>
            <meta content='Nike &amp; Adidas Running Tee' property='og:title'>
            <meta property="product:price:currency" content="INR">
            <meta property="product:price:amount" content="1,199">
            <meta property="product:brand" content="Nike">
            </head></html>
        """.trimIndent()

        val product = HtmlMetadataExtractor.extract(
            dealId = "d2",
            html = html,
            pageUrl = "https://www.amazon.in/dp/B0123",
            nowEpochMillis = 500L
        )
        assertNotNull(product)
        assertEquals("Nike & Adidas Running Tee", product?.title)
        assertEquals("Nike", product?.brand)
        assertEquals(1199.0, product?.sellingPriceInr ?: 0.0, 0.01)
        assertEquals(ExtractionSource.OPEN_GRAPH, product?.source)
        assertEquals(ExtractionConfidence.MEDIUM, product?.confidence)
    }

    @Test
    fun extract_nonInrCurrency_ignoresForeignPrice() {
        val html = """
            <html><head>
            <script type="application/ld+json">
            {"@type":"Product","name":"Jacket","offers":{"priceCurrency":"USD","price":"49.99"}}
            </script>
            </head></html>
        """.trimIndent()

        val product = HtmlMetadataExtractor.extract("d3", html, "https://example.com/p/1", 100L)
        assertNotNull(product)
        assertEquals("Jacket", product?.title)
        assertNull(product?.sellingPriceInr)
        assertEquals(ExtractionConfidence.MEDIUM, product?.confidence)
    }

    @Test
    fun extract_emptyHtml_returnsNull() {
        assertNull(HtmlMetadataExtractor.extract("d4", "<html><body>Hello</body></html>", "https://example.com", 100L))
    }
}
