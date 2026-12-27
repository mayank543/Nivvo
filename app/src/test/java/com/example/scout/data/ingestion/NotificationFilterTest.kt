package com.example.scout.data.ingestion

import com.example.scout.domain.model.MonitoredApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationFilterTest {

    private val defaultPackages = MonitoredApp.defaultPackages

    @Test
    fun evaluate_disabledMasterToggle_returnsNull() {
        val snapshot = NotificationSnapshot(
            packageName = MonitoredApp.FLIPKART.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Big Sale",
            text = "50% off running shorts",
            bigText = null
        )
        assertNull(NotificationFilter.evaluate(snapshot, ingestionEnabled = false, defaultPackages))
    }

    @Test
    fun evaluate_nonAllowlistedApp_isIgnored() {
        val snapshot = NotificationSnapshot(
            packageName = "com.whatsapp",
            isOngoing = false,
            isGroupSummary = false,
            title = "Friend",
            text = "Check this deal 50% off https://amazon.in/dp/B123",
            bigText = null
        )
        assertNull(NotificationFilter.evaluate(snapshot, ingestionEnabled = true, defaultPackages))
    }

    @Test
    fun evaluate_ongoingOrGroupSummary_isSkipped() {
        val ongoing = NotificationSnapshot(
            packageName = MonitoredApp.TELEGRAM.packageName,
            isOngoing = true,
            isGroupSummary = false,
            title = "Deals",
            text = "50% off https://amzn.in/d/abc",
            bigText = null
        )
        val summary = ongoing.copy(isOngoing = false, isGroupSummary = true)
        assertNull(NotificationFilter.evaluate(ongoing, true, defaultPackages))
        assertNull(NotificationFilter.evaluate(summary, true, defaultPackages))
    }

    @Test
    fun evaluate_prefersBigTextOverText() {
        val snapshot = NotificationSnapshot(
            packageName = MonitoredApp.TELEGRAM.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Loot Deals",
            text = "Nike shorts...",
            bigText = "Nike Dri-FIT Shorts at ₹899 https://www.flipkart.com/p/123"
        )
        val result = NotificationFilter.evaluate(snapshot, true, defaultPackages)
        assertNotNull(result)
        assertEquals("Nike Dri-FIT Shorts at ₹899 https://www.flipkart.com/p/123", result?.rawText)
    }

    @Test
    fun evaluate_telegramPersonalChat_isIgnored() {
        val personal = NotificationSnapshot(
            packageName = MonitoredApp.TELEGRAM.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Rohan",
            text = "Hey, are we meeting at 6pm?",
            bigText = null
        )
        assertNull(NotificationFilter.evaluate(personal, true, defaultPackages))
    }

    @Test
    fun evaluate_telegramCallOrSystemNoise_isIgnored() {
        val call = NotificationSnapshot(
            packageName = MonitoredApp.TELEGRAM.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Deals Channel",
            text = "Pinned a message with coupon offer",
            bigText = null
        )
        assertNull(NotificationFilter.evaluate(call, true, defaultPackages))
    }

    @Test
    fun evaluate_telegramPriceOrDiscountWithoutUrl_isCaptured() {
        val snapshot = NotificationSnapshot(
            packageName = MonitoredApp.TELEGRAM.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Sports Deals India",
            text = "Price drop: Adidas running shorts now ₹799 (60% off)",
            bigText = null,
            subText = "Deals"
        )
        val result = NotificationFilter.evaluate(snapshot, true, defaultPackages)
        assertNotNull(result)
        assertEquals("Sports Deals India (Deals)", result?.rawTitle)
    }

    @Test
    fun evaluate_shoppingAppTransactionalAlert_isIgnored() {
        val delivered = NotificationSnapshot(
            packageName = MonitoredApp.AMAZON_INDIA.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Delivered",
            text = "Your order has been delivered today.",
            bigText = null
        )
        val otp = NotificationSnapshot(
            packageName = MonitoredApp.FLIPKART.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Flipkart",
            text = "123456 is your OTP for login.",
            bigText = null
        )
        assertNull(NotificationFilter.evaluate(delivered, true, defaultPackages))
        assertNull(NotificationFilter.evaluate(otp, true, defaultPackages))
    }

    @Test
    fun evaluate_shoppingAppPromo_isCaptured() {
        val promo = NotificationSnapshot(
            packageName = MonitoredApp.DECATHLON_INDIA.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Running gear",
            text = "Lightweight jackets starting at ₹999",
            bigText = null
        )
        assertNotNull(NotificationFilter.evaluate(promo, true, defaultPackages))
    }
}
