package com.example.scout.domain.validation

import java.net.URI

data class WishlistValidationErrors(
    val titleError: String? = null,
    val brandsError: String? = null,
    val budgetError: String? = null,
    val discountError: String? = null,
    val urlError: String? = null
) {
    val hasErrors: Boolean
        get() = titleError != null ||
            brandsError != null ||
            budgetError != null ||
            discountError != null ||
            urlError != null
}

object WishlistValidator {

    /**
     * Parses a comma-separated string into trimmed, case-insensitively deduplicated terms.
     */
    fun parseTerms(raw: String): List<String> {
        val seen = linkedSetOf<String>()
        val result = mutableListOf<String>()
        raw.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { term ->
                val key = term.lowercase()
                if (seen.add(key)) {
                    result.add(term)
                }
            }
        return result
    }

    fun validate(
        title: String,
        preferredBrands: List<String>,
        excludedBrands: List<String>,
        minBudgetText: String,
        maxBudgetText: String,
        minDiscountText: String,
        productUrlText: String
    ): WishlistValidationErrors {
        val titleError = if (title.isBlank()) "Enter a product or category name." else null

        val preferredKeys = preferredBrands.map { it.lowercase() }.toSet()
        val overlappingBrand = excludedBrands.firstOrNull { it.lowercase() in preferredKeys }
        val brandsError = if (overlappingBrand != null) {
            "\"$overlappingBrand\" cannot be both preferred and excluded."
        } else {
            null
        }

        val minBudget = parseOptionalNonNegativeInt(minBudgetText)
        val maxBudget = parseOptionalNonNegativeInt(maxBudgetText)
        val budgetError = when {
            minBudgetText.isNotBlank() && minBudget == null -> "Minimum budget must be a whole number (0 or higher)."
            maxBudgetText.isNotBlank() && maxBudget == null -> "Maximum budget must be a whole number (0 or higher)."
            minBudget != null && maxBudget != null && minBudget > maxBudget ->
                "Minimum budget cannot exceed maximum budget."
            else -> null
        }

        val discount = parseOptionalNonNegativeInt(minDiscountText)
        val discountError = when {
            minDiscountText.isBlank() -> null
            discount == null || discount !in 1..95 -> "Discount target must be between 1% and 95%."
            else -> null
        }

        val urlError = if (productUrlText.isNotBlank() && !isValidHttpUrl(productUrlText.trim())) {
            "Enter a valid http:// or https:// product URL."
        } else {
            null
        }

        return WishlistValidationErrors(
            titleError = titleError,
            brandsError = brandsError,
            budgetError = budgetError,
            discountError = discountError,
            urlError = urlError
        )
    }

    fun parseOptionalNonNegativeInt(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val value = trimmed.toIntOrNull() ?: return null
        return if (value >= 0) value else null
    }

    private fun isValidHttpUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        val scheme = uri.scheme?.lowercase()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}
