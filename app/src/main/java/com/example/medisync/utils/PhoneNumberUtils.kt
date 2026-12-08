package com.example.medisync.utils

object PhoneNumberUtils {

    private const val DEFAULT_COUNTRY_CODE = "+91"

    /**
     * Normalizes any Indian or international phone input into canonical E.164 format.
     * Examples:
     *  - "9876543210" -> "+919876543210"
     *  - "098765 43210" -> "+919876543210"
     *  - "+91 98765-43210" -> "+919876543210"
     *  - "919876543210" -> "+919876543210"
     */
    fun normalizeToE164(raw: String, defaultCountryCode: String = DEFAULT_COUNTRY_CODE): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val hasLeadingPlus = trimmed.startsWith("+")
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return null

        if (hasLeadingPlus) {
            return if (digitsOnly.length in 10..15) "+$digitsOnly" else null
        }

        return when {
            digitsOnly.length == 10 -> "$defaultCountryCode$digitsOnly"
            digitsOnly.length == 11 && digitsOnly.startsWith("0") ->
                "$defaultCountryCode${digitsOnly.drop(1)}"
            digitsOnly.length == 12 && digitsOnly.startsWith("91") ->
                "+$digitsOnly"
            else -> null
        }
    }

    /**
     * Extracts a clean 10-digit Indian local number for form inputs.
     */
    fun extractTenDigits(raw: String): String {
        val digitsOnly = raw.filter { it.isDigit() }
        return when {
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> digitsOnly.drop(2)
            digitsOnly.length == 11 && digitsOnly.startsWith("0") -> digitsOnly.drop(1)
            digitsOnly.length > 10 -> digitsOnly.takeLast(10)
            else -> digitsOnly
        }
    }

    fun isValidIndianTenDigit(raw: String): Boolean {
        val digits = extractTenDigits(raw)
        return digits.length == 10 && digits.all { it.isDigit() }
    }

    /**
     * Formats canonical or raw phone numbers nicely for display, e.g. "+91 98765 43210".
     */
    fun formatForDisplay(raw: String): String {
        if (raw.isBlank()) return ""
        val e164 = normalizeToE164(raw) ?: return raw
        return if (e164.startsWith("+91") && e164.length == 13) {
            "+91 ${e164.substring(3, 8)} ${e164.substring(8)}"
        } else {
            e164
        }
    }

    /**
     * Returns all likely stored variants for backward-compatible Firestore queries (whereIn).
     */
    fun lookupVariants(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val variants = linkedSetOf<String>()
        normalizeToE164(trimmed)?.let { variants.add(it) }
        val tenDigits = extractTenDigits(trimmed)
        if (tenDigits.length == 10) {
            variants.add(tenDigits)
            variants.add("+91$tenDigits")
        }
        variants.add(trimmed)
        return variants.toList()
    }

    /**
     * Returns digits without '+' for https://wa.me/<digits> links.
     */
    fun toWhatsAppDigits(raw: String): String {
        val e164 = normalizeToE164(raw) ?: raw
        return e164.filter { it.isDigit() }
    }
}
