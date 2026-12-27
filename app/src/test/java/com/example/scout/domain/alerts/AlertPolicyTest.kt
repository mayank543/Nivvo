package com.example.scout.domain.alerts

import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {

    @Test
    fun decide_alertsDisabled_suppressesEvenBuyNow() {
        val prefs = UserPreferences(alertsEnabled = false)
        val result = AlertPolicy.decide("fp1", eval(OpportunityVerdict.BUY_NOW), null, prefs)
        assertTrue(result is AlertDecision.Suppress)
    }

    @Test
    fun decide_duplicateFingerprint_isSuppressed() {
        val prefs = UserPreferences(alertsEnabled = true, alertedFingerprints = listOf("fp1"))
        val result = AlertPolicy.decide("fp1", eval(OpportunityVerdict.BUY_NOW), null, prefs)
        assertTrue(result is AlertDecision.Suppress)
    }

    @Test
    fun decide_dismissedOrPurchased_isSuppressed() {
        val prefs = UserPreferences(alertsEnabled = true)
        assertTrue(AlertPolicy.decide("fp1", eval(OpportunityVerdict.BUY_NOW), DealFeedbackStatus.DISMISSED, prefs) is AlertDecision.Suppress)
        assertTrue(AlertPolicy.decide("fp1", eval(OpportunityVerdict.BUY_NOW), DealFeedbackStatus.PURCHASED, prefs) is AlertDecision.Suppress)
    }

    @Test
    fun decide_buyNowOnlyThreshold_sendsHighForBuyNowAndSuppressesOthers() {
        val prefs = UserPreferences(alertsEnabled = true, alertThreshold = AlertThreshold.BUY_NOW_ONLY)
        assertEquals(
            AlertDecision.Send(AlertPriorityChannel.HIGH),
            AlertPolicy.decide("fp1", eval(OpportunityVerdict.BUY_NOW), null, prefs)
        )
        assertTrue(AlertPolicy.decide("fp2", eval(OpportunityVerdict.WORTH_CONSIDERING), null, prefs) is AlertDecision.Suppress)
        assertTrue(AlertPolicy.decide("fp3", eval(OpportunityVerdict.KEEP_WATCHING), null, prefs) is AlertDecision.Suppress)
        assertTrue(AlertPolicy.decide("fp4", eval(OpportunityVerdict.NOT_RELEVANT), null, prefs) is AlertDecision.Suppress)
    }

    @Test
    fun decide_worthConsideringThreshold_sendsStandardChannel() {
        val prefs = UserPreferences(
            alertsEnabled = true,
            alertThreshold = AlertThreshold.BUY_NOW_AND_WORTH_CONSIDERING
        )
        assertEquals(
            AlertDecision.Send(AlertPriorityChannel.STANDARD),
            AlertPolicy.decide("fp1", eval(OpportunityVerdict.WORTH_CONSIDERING), DealFeedbackStatus.SAVED, prefs)
        )
        assertTrue(AlertPolicy.decide("fp2", eval(OpportunityVerdict.KEEP_WATCHING), null, prefs) is AlertDecision.Suppress)
    }

    private fun eval(verdict: OpportunityVerdict) = DealEvaluation(
        dealId = "d1",
        verdict = verdict,
        reasons = listOf("Test reason")
    )
}
