package com.example.scout.domain.alerts

import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.DealEvaluation
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.OpportunityVerdict
import com.example.scout.domain.model.UserPreferences

enum class AlertPriorityChannel {
    HIGH,
    STANDARD
}

sealed interface AlertDecision {
    data class Send(val channel: AlertPriorityChannel) : AlertDecision
    data class Suppress(val reason: String) : AlertDecision
}

/**
 * Pure Kotlin notification gating policy.
 *
 * Prefers silence over sending low-value or duplicate alerts.
 */
object AlertPolicy {

    fun decide(
        fingerprint: String,
        evaluation: DealEvaluation,
        feedbackStatus: DealFeedbackStatus?,
        preferences: UserPreferences
    ): AlertDecision {
        if (!preferences.alertsEnabled) {
            return AlertDecision.Suppress("Alerts disabled")
        }
        if (fingerprint in preferences.alertedFingerprints) {
            return AlertDecision.Suppress("Already alerted for this deal")
        }
        if (feedbackStatus == DealFeedbackStatus.DISMISSED || feedbackStatus == DealFeedbackStatus.PURCHASED) {
            return AlertDecision.Suppress("Deal already dismissed or purchased")
        }

        return when (evaluation.verdict) {
            OpportunityVerdict.BUY_NOW -> AlertDecision.Send(AlertPriorityChannel.HIGH)
            OpportunityVerdict.WORTH_CONSIDERING -> {
                if (preferences.alertThreshold == AlertThreshold.BUY_NOW_AND_WORTH_CONSIDERING) {
                    AlertDecision.Send(AlertPriorityChannel.STANDARD)
                } else {
                    AlertDecision.Suppress("Threshold set to Buy now only")
                }
            }
            OpportunityVerdict.KEEP_WATCHING -> AlertDecision.Suppress("Still watching — not compelling yet")
            OpportunityVerdict.NOT_RELEVANT -> AlertDecision.Suppress("Not relevant to active wishlist")
        }
    }
}
