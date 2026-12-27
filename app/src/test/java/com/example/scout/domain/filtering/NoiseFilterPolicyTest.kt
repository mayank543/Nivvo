package com.example.scout.domain.filtering

import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.RawDealInput
import com.example.scout.domain.model.UserPreferences
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NoiseFilterPolicyTest {

    private val defaultPrefs = UserPreferences(
        hideWomensAndKids = true,
        hideUnrelatedCategories = true
    )

    @Test
    fun hidesWomensAndKidsItemsWhenNotInWishlist() {
        assertNotNull(check("Women's Floral Kurti 60% off"))
        assertNotNull(check("Designer Saree deal ₹799"))
        assertNotNull(check("Baby diapers jumbo pack ₹499"))
    }

    @Test
    fun hidesAppliancesAndUnrelatedCategoriesWhenNotInWishlist() {
        assertNotNull(check("Samsung 43 inch Smart TV 50% off"))
        assertNotNull(check("Bajaj 15L Geyser at ₹4,999"))
        assertNotNull(check("Crompton 3L Geezer ₹190"))
        assertNotNull(check("Havells Geizer 10L ₹3,999"))
        assertNotNull(check("Instant Water Heater deal ₹1,499"))
        assertNotNull(check("LG Front Load Washing Machine"))
        assertNotNull(check("Prestige Pressure Cooker 5L"))
    }

    @Test
    fun allowsMensFashionAndUnisexItems() {
        assertNull(check("U.S. Polo Assn. Men Solid Polo T-shirt ₹899"))
        assertNull(check("Nike Men & Women Running Shoes ₹2,499"))
        assertNull(check("Adidas Black Joggers ₹1,199"))
    }

    @Test
    fun activeWishlistMatchAlwaysBypassesNoiseFilter() {
        val relevantTvEval = DealEvaluation(
            dealId = "d1",
            verdict = OpportunityVerdict.BUY_NOW,
            matchedWishlistItemId = "w-tv",
            matchedWishlistTitle = "Smart TV"
        )
        assertNull(
            NoiseFilterPolicy.exclusionReason(
                deal = deal("Samsung 43 inch Smart TV ₹24,999"),
                enrichment = null,
                evaluation = relevantTvEval,
                preferences = defaultPrefs
            )
        )
    }

    @Test
    fun respectsDisabledFilterToggles() {
        val allOff = UserPreferences(hideWomensAndKids = false, hideUnrelatedCategories = false)
        assertNull(check("Women's Kurti ₹499", prefs = allOff))
        assertNull(check("Bajaj Geyser ₹4,999", prefs = allOff))
    }

    private fun check(text: String, prefs: UserPreferences = defaultPrefs): String? =
        NoiseFilterPolicy.exclusionReason(
            deal = deal(text),
            enrichment = null,
            evaluation = DealEvaluation("d1", OpportunityVerdict.NOT_RELEVANT),
            preferences = prefs
        )

    private fun deal(text: String) = RawDealInput(
        id = "d1",
        source = DealSource.NOTIFICATION,
        rawText = text,
        fingerprint = "fp-1",
        receivedAtEpochMillis = 100L
    )
}
