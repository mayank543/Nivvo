package com.example.scout.domain.extraction

import com.example.scout.domain.dedup.DealFingerprinter

object RetailerCatalog {

    private val DOMAIN_TO_RETAILER = listOf(
        "flipkart.com" to "Flipkart",
        "fkrt.it" to "Flipkart",
        "fkrt.co" to "Flipkart",
        "amazon.in" to "Amazon India",
        "amzn.in" to "Amazon India",
        "amzn.to" to "Amazon India",
        "decathlon.in" to "Decathlon India",
        "myntra.com" to "Myntra",
        "ajio.com" to "Ajio"
    )

    fun retailerForUrl(url: String?): String? {
        val host = DealFingerprinter.displayHost(url) ?: return null
        return DOMAIN_TO_RETAILER.firstOrNull { (domain, _) ->
            host == domain || host.endsWith(".$domain")
        }?.second ?: host
    }
}
