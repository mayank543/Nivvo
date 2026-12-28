package com.example.scout.domain.model

/**
 * Default supported notification sources. Package IDs correspond to Android Play Store releases.
 */
enum class MonitoredApp(
    val displayName: String,
    val packageName: String
) {
    TELEGRAM("Telegram", "org.telegram.messenger"),
    FLIPKART("Flipkart", "com.flipkart.android"),
    AMAZON_INDIA("Amazon India", "in.amazon.mShop.android.shopping"),
    MYNTRA("Myntra", "com.myntra.android"),
    DECATHLON_INDIA("Decathlon India", "com.evamall.evacustomer");

    companion object {
        val defaultPackages: Set<String> = entries.map { it.packageName }.toSet()

        fun displayNameFor(packageName: String): String =
            entries.firstOrNull { it.packageName == packageName }?.displayName ?: packageName
    }
}

enum class AlertThreshold {
    BUY_NOW_ONLY,
    BUY_NOW_AND_WORTH_CONSIDERING
}

data class UserPreferences(
    val currencyCode: String = "INR",
    val notificationIngestionEnabled: Boolean = false,
    val monitoredPackages: Set<String> = MonitoredApp.defaultPackages,
    val alertsEnabled: Boolean = false,
    val alertThreshold: AlertThreshold = AlertThreshold.BUY_NOW_ONLY,
    val alertedFingerprints: List<String> = emptyList(),
    val hideWomensAndKids: Boolean = true,
    val hideUnrelatedCategories: Boolean = true,
    val archivedDealIds: List<String> = emptyList(),
    val preferenceLearningEnabled: Boolean = false,
    val hiddenLearnedKeys: List<String> = emptyList(),
    val manualLearnedOverrides: Map<String, Double> = emptyMap(),
    val llmFallbackEnabled: Boolean = false,
    val llmCloudEnabled: Boolean = false,
    val geminiModelName: String = DEFAULT_GEMINI_MODEL,
    val llmDailyCap: Int = DEFAULT_LLM_DAILY_CAP
) {
    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash-lite"
        const val DEFAULT_LLM_DAILY_CAP = 20
    }
}
