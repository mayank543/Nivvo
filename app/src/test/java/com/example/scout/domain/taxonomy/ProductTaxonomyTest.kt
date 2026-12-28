package com.example.scout.domain.taxonomy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductTaxonomyTest {

    @Test
    fun classifiesMensClothingSubcategories() {
        val tee = ProductTaxonomy.classify("Nike Men's Solid Polo T-shirt")
        assertEquals(ProductDomain.FASHION, tee.domain)
        assertEquals("Men's Fashion", tee.group)
        assertEquals("T-Shirts", tee.subcategory)
        assertEquals(DealGender.MEN, tee.genderHint)
        assertTrue(tee.isAllowedByDefault)

        val joggers = ProductTaxonomy.classify("Adidas Black Sweatpants")
        assertEquals(ProductDomain.FASHION, joggers.domain)
        assertEquals("Sweatpants & Joggers", joggers.subcategory)
        assertTrue(joggers.isAllowedByDefault)
    }

    @Test
    fun classifiesWomensKidsAndBeautyAsDisallowed() {
        val clovia = ProductTaxonomy.classify("Clovia Cotton T-shirt ₹399")
        assertEquals(DealGender.WOMEN, clovia.genderHint)
        assertFalse(clovia.isAllowedByDefault)

        val lipstick = ProductTaxonomy.classify("Maybelline Matte Lipstick")
        assertEquals(ProductDomain.BEAUTY, lipstick.domain)
        assertFalse(lipstick.isAllowedByDefault)

        val diapers = ProductTaxonomy.classify("Pampers Baby Diapers")
        assertEquals(DealGender.KIDS, diapers.genderHint)
        assertFalse(diapers.isAllowedByDefault)
    }

    @Test
    fun classifiesPersonalCareAppliancesElectronicsAndGroceries() {
        val faceWash = ProductTaxonomy.classify("Minimalist 2% Salicylic Acid Face Wash")
        assertEquals(ProductDomain.PERSONAL_CARE, faceWash.domain)
        assertEquals("Face Wash & Cleansers", faceWash.subcategory)
        assertTrue(faceWash.isAllowedByDefault)

        val geyser = ProductTaxonomy.classify("Bajaj 15L Geyser")
        assertEquals(ProductDomain.HOME_APPLIANCES, geyser.domain)
        assertFalse(geyser.isAllowedByDefault)

        val tv = ProductTaxonomy.classify("Samsung 43 inch Smart TV")
        assertEquals(ProductDomain.ELECTRONICS, tv.domain)
        assertFalse(tv.isAllowedByDefault)

        val oats = ProductTaxonomy.classify("Masala Oats 1kg pack")
        assertEquals(ProductDomain.GROCERIES, oats.domain)
        assertFalse(oats.isAllowedByDefault)
    }

    @Test
    fun detectsUnisexWhenBothMenAndWomenMentioned() {
        val shoes = ProductTaxonomy.classify("Nike Men & Women Running Shoes")
        assertEquals(DealGender.UNISEX, shoes.genderHint)
        assertTrue(shoes.isAllowedByDefault)
    }
}
