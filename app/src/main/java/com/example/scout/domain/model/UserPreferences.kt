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
    DECATHLON_INDIA("Decathlon India", "com.evamall.evacustomer");

    companion object {
        val defaultPackages: Set<String> = entries.map { it.packageName }.toSet()
    }
}

data class UserPreferences(
    val currencyCode: String = "INR",
    val notificationIngestionEnabled: Boolean = false,
    val monitoredPackages: Set<String> = MonitoredApp.defaultPackages
)
