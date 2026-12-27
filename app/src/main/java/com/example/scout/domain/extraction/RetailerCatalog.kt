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
        "myntr.it" to "Myntra",
        "myntr.in" to "Myntra",
        "ajio.com" to "Ajio",
        "ajio.co" to "Ajio",
        "ajiio.in" to "Ajio",
        "nykaaman.com" to "Nykaa Man",
        "nykaa.com" to "Nykaa",
        "nykaa.in" to "Nykaa",
        "tatacliq.com" to "Tata CLiQ",
        "meesho.com" to "Meesho",
        "westside.com" to "Westside",
        "zara.com" to "Zara",
        "hm.com" to "H&M",
        "uniqlo.com" to "Uniqlo",
        "zudio.com" to "Zudio"
    )

    private val TEXT_TO_RETAILER = listOf(
        Regex("""\bmyntra\b""", RegexOption.IGNORE_CASE) to "Myntra",
        Regex("""\bflipkart\b""", RegexOption.IGNORE_CASE) to "Flipkart",
        Regex("""\bamazon(?:\s*india|\.in)?\b""", RegexOption.IGNORE_CASE) to "Amazon India",
        Regex("""\bdecathlon(?:\s*india)?\b""", RegexOption.IGNORE_CASE) to "Decathlon India",
        Regex("""\bajio\b""", RegexOption.IGNORE_CASE) to "Ajio",
        Regex("""\bnykaa\s*man\b""", RegexOption.IGNORE_CASE) to "Nykaa Man",
        Regex("""\bnykaa\b""", RegexOption.IGNORE_CASE) to "Nykaa",
        Regex("""\btata\s*cliq\b""", RegexOption.IGNORE_CASE) to "Tata CLiQ",
        Regex("""\bmeesho\b""", RegexOption.IGNORE_CASE) to "Meesho",
        Regex("""\bwestside\b""", RegexOption.IGNORE_CASE) to "Westside",
        Regex("""\buniqlo\b""", RegexOption.IGNORE_CASE) to "Uniqlo",
        Regex("""\bzara\b""", RegexOption.IGNORE_CASE) to "Zara",
        Regex("""\bh\s*&\s*m\b""", RegexOption.IGNORE_CASE) to "H&M",
        Regex("""\bzudio\b""", RegexOption.IGNORE_CASE) to "Zudio"
    )

    fun retailerForUrl(url: String?): String? {
        val host = DealFingerprinter.displayHost(url) ?: return null
        return knownRetailerForUrl(url) ?: host
    }

    fun knownRetailerForUrl(url: String?): String? {
        val host = DealFingerprinter.displayHost(url) ?: return null
        return DOMAIN_TO_RETAILER.firstOrNull { (domain, _) ->
            host == domain || host.endsWith(".$domain")
        }?.second
    }

    fun retailerFromText(text: String): String? =
        TEXT_TO_RETAILER.firstOrNull { (regex, _) -> regex.containsMatchIn(text) }?.second
}
