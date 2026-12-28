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
        assertNotNull(check("Maybelline Lipstick 40% off"))
        assertNotNull(check("Clovia woman clothing ₹499"))
        assertNotNull(check("Clovia Cotton Nightwear ₹599"))
        assertNotNull(check("Zivame Sports Bra ₹699"))
        assertNotNull(check("Biba Anarkali ₹1,299"))
    }

    @Test
    fun womensDealIsStillBlockedWhenMatchingAMensOrUnisexWishlistItem() {
        val mensTshirtWish = com.example.scout.domain.model.WishlistItem(
            id = "w-tee",
            title = "Black T-shirt",
            category = "Topwear",
            createdAtEpochMillis = 1L,
            updatedAtEpochMillis = 1L
        )
        val eval = DealEvaluation(
            dealId = "d1",
            verdict = OpportunityVerdict.WORTH_CONSIDERING,
            matchedWishlistItemId = "w-tee",
            matchedWishlistTitle = "Black T-shirt"
        )
        assertNotNull(
            NoiseFilterPolicy.exclusionReason(
                deal = deal("Clovia Women's Black T-shirt ₹399"),
                enrichment = null,
                evaluation = eval,
                preferences = defaultPrefs,
                matchedWishlistItem = mensTshirtWish
            )
        )
    }

    @Test
    fun hidesFoodAppliancesElectronicsAndGenericSpamByAllowlist() {
        assertNotNull(check("Samsung 43 inch Smart TV 50% off"))
        assertNotNull(check("Bajaj 15L Geyser at ₹4,999"))
        assertNotNull(check("Crompton 3L Geezer ₹190"))
        assertNotNull(check("Amul Ice Cream Tub ₹199"))
        assertNotNull(check("Saffola Cooking Oil 5L ₹699"))
        assertNotNull(check("Masala Oats 1kg pack ₹149"))
        assertNotNull(check("Protein Bar box of 12 ₹499"))
        assertNotNull(check("Crazy Deals ₹190"))
    }

    @Test
    fun allowsMensClothingFootwearAndFashionAccessories() {
        assertNull(check("U.S. Polo Assn. Men Solid Polo T-shirt ₹899"))
        assertNull(check("Nike Men & Women Running Shoes ₹2,499"))
        assertNull(check("Adidas Black Joggers ₹1,199"))
        assertNull(check("Casio Analog Men's Watch ₹1,999"))
        assertNull(check("Wildcraft Leather Wallet ₹499"))
    }

    @Test
    fun allowsMensGroomingAndDermatologistSkincare() {
        assertNull(check("CeraVe Foaming Face Wash 236ml ₹899"))
        assertNull(check("Minimalist SPF 50 Sunscreen 50g ₹349"))
        assertNull(check("Cetaphil Gentle Skin Cleanser 250ml ₹499"))
        assertNull(check("The Derma Co 10% Niacinamide Serum ₹449"))
        assertNull(check("Philips Beard Trimmer ₹1,299"))
        assertNull(check("Nivea Men Deodorant Roll-on ₹169"))
    }

    @Test
    fun activeWishlistMatchAlwaysBypassesAllowlist() {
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
    fun womensDealAllowedOnlyWhenWishlistExplicitlyRequestsIt() {
        val giftWish = com.example.scout.domain.model.WishlistItem(
            id = "w-gift",
            title = "Women's Kurti for Mom",
            category = "Gift",
            createdAtEpochMillis = 1L,
            updatedAtEpochMillis = 1L
        )
        val eval = DealEvaluation(
            dealId = "d1",
            verdict = OpportunityVerdict.WORTH_CONSIDERING,
            matchedWishlistItemId = "w-gift",
            matchedWishlistTitle = "Women's Kurti for Mom"
        )
        assertNull(
            NoiseFilterPolicy.exclusionReason(
                deal = deal("Biba Women's Floral Kurti ₹899"),
                enrichment = null,
                evaluation = eval,
                preferences = defaultPrefs,
                matchedWishlistItem = giftWish
            )
        )
    }

    @Test
    fun respectsDisabledFilterToggles() {
        val allOff = UserPreferences(hideWomensAndKids = false, hideUnrelatedCategories = false)
        assertNull(check("Women's Kurti ₹499", prefs = allOff))
        assertNull(check("Masala Oats ₹149", prefs = allOff))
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
