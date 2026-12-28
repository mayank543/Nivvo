package com.example.scout.domain.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareIntentClassifierTest {

    @Test
    fun bareInstagramLinkFlagsNeedsContextAndLinkKind() {
        val assessment = ShareIntentClassifier.assessTextShare(
            rawSubject = null,
            rawText = "https://www.instagram.com/reel/Cx12345/?igsh=abc"
        )
        assertEquals(SharedItemKind.LINK, assessment.kind)
        assertTrue(assessment.needsContext)
        assertTrue(assessment.extractedUrl?.contains("instagram.com") == true)
    }

    @Test
    fun socialLinkWithCaptionKeepsNeedsContextTrue() {
        val assessment = ShareIntentClassifier.assessTextShare(
            rawSubject = null,
            rawText = "Look at this cool navy linen shirt outfit https://www.instagram.com/p/Abc123/"
        )
        assertEquals(SharedItemKind.TEXT, assessment.kind)
        assertTrue("Social hosts never get scraped so needsContext stays true", assessment.needsContext)
    }

    @Test
    fun productUrlWithRichCaptionDoesNotNeedContext() {
        val assessment = ShareIntentClassifier.assessTextShare(
            rawSubject = "Myntra",
            rawText = "Check out Roadster Men Navy Linen Shirt at 60% off https://www.myntra.com/shirts/roadster/123"
        )
        assertEquals(SharedItemKind.TEXT, assessment.kind)
        assertFalse(assessment.needsContext)
    }
}
