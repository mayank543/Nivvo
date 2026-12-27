package com.example.scout.data.ingestion

import com.example.scout.domain.model.MonitoredApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDiagnosticsTest {

    @Test
    fun record_tracksCountersAndCapsRecentEvents() {
        val diagnostics = NotificationDiagnostics(maxEvents = 2, clock = { 100L })
        diagnostics.setListenerConnected(true)
        diagnostics.record(MonitoredApp.MYNTRA.packageName, DiagnosticStatus.CAPTURED, "Saved to Home")
        diagnostics.record(MonitoredApp.TELEGRAM.packageName, DiagnosticStatus.IGNORED, "No deal signal")
        diagnostics.record(MonitoredApp.FLIPKART.packageName, DiagnosticStatus.DUPLICATE, "Duplicate skipped")

        val state = diagnostics.state.value
        assertTrue(state.isListenerConnected)
        assertEquals(3, state.totalSeen)
        assertEquals(1, state.totalCaptured)
        assertEquals(2, state.recentEvents.size)
        assertEquals("Flipkart", state.recentEvents.first().appLabel)
    }

    @Test
    fun clear_resetsEventsAndCountersButPreservesConnectionState() {
        val diagnostics = NotificationDiagnostics()
        diagnostics.setListenerConnected(true)
        diagnostics.record(MonitoredApp.MYNTRA.packageName, DiagnosticStatus.CAPTURED, "Saved")
        diagnostics.clear()

        val state = diagnostics.state.value
        assertTrue(state.isListenerConnected)
        assertEquals(0, state.totalSeen)
        assertEquals(0, state.totalCaptured)
        assertTrue(state.recentEvents.isEmpty())

        diagnostics.setListenerConnected(false)
        assertFalse(diagnostics.state.value.isListenerConnected)
    }

    @Test
    fun myntraIsIncludedAndEvaluatedCorrectly() {
        assertEquals("Myntra", MonitoredApp.displayNameFor("com.myntra.android"))
        val snapshot = NotificationSnapshot(
            packageName = MonitoredApp.MYNTRA.packageName,
            isOngoing = false,
            isGroupSummary = false,
            title = "Flat 50% off Nike",
            text = "Black running shorts now ₹999",
            bigText = null
        )
        val decision = NotificationFilter.evaluateWithReason(
            snapshot = snapshot,
            ingestionEnabled = true,
            monitoredPackages = MonitoredApp.defaultPackages
        )
        assertTrue(decision is NotificationFilterDecision.Capture)
    }
}
