package com.example.medisync.model

import com.example.medisync.utils.FirestoreIdGenerator
import com.google.firebase.firestore.Exclude

data class ContactModel(
    val id: String = FirestoreIdGenerator.contactId("contact", "item"),
    val name: String = "",
    val role: String = "Doctor",
    val experience: String = "",
    val phone: String = "",
    val imageResName: String = "holding_flowers", // "doctor1", "doctor2", "holding_flowers"
    val headingItem: Boolean = false,
    val category: String = "Doctor"
)

data class AppConfig(
    val contacts: List<ContactModel> = emptyList(),
    val privacyPolicyUrl: String = DEFAULT_PRIVACY_POLICY_URL,
    val termsOfServiceUrl: String = DEFAULT_TERMS_OF_SERVICE_URL,
    val contactUsUrl: String = DEFAULT_CONTACT_US_URL,
    val rateAppUrl: String = DEFAULT_RATE_APP_URL,
    val shareAppUrl: String = DEFAULT_SHARE_APP_URL
) {
    @Exclude
    fun resolvedPrivacyPolicyUrl(): String =
        privacyPolicyUrl.trim().takeIf { isValidHttpsUrl(it) } ?: DEFAULT_PRIVACY_POLICY_URL

    @Exclude
    fun resolvedTermsOfServiceUrl(): String =
        termsOfServiceUrl.trim().takeIf { isValidHttpsUrl(it) } ?: DEFAULT_TERMS_OF_SERVICE_URL

    @Exclude
    fun resolvedContactUsUrl(): String =
        contactUsUrl.trim().takeIf { isValidContactUrl(it) } ?: DEFAULT_CONTACT_US_URL

    @Exclude
    fun resolvedRateAppUrl(): String =
        rateAppUrl.trim().takeIf { isValidHttpsUrl(it) } ?: DEFAULT_RATE_APP_URL

    @Exclude
    fun resolvedShareAppUrl(): String =
        shareAppUrl.trim()
            .takeIf { isValidHttpsUrl(it) && !it.equals(LEGACY_SHARE_APP_URL, ignoreCase = true) }
            ?: DEFAULT_SHARE_APP_URL

    companion object {
        const val DEFAULT_PRIVACY_POLICY_URL =
            "https://sites.google.com/view/balajimedilab-legal/home"
        const val DEFAULT_TERMS_OF_SERVICE_URL =
            "https://sites.google.com/view/balajimedilab-legal/terms-and-conditions"
        const val DEFAULT_CONTACT_US_URL =
            "https://t.me/swamiashok220"
        const val DEFAULT_RATE_APP_URL =
            "https://play.google.com/store/apps/details?id=com.balajimedilab.app"
        const val DEFAULT_SHARE_APP_URL =
            "https://play.google.com/store/apps/details?id=com.balajimedilab.app"
        const val LEGACY_SHARE_APP_URL =
            "https://medisync-4c8c0.web.app"

        fun isValidHttpsUrl(url: String): Boolean {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://")) return false
            if (trimmed.any { it.isWhitespace() }) return false
            val hostPart = trimmed.removePrefix("https://").substringBefore("/")
            return hostPart.contains(".") && hostPart.length >= 4 && !hostPart.startsWith(".") && !hostPart.endsWith(".")
        }

        fun isValidContactUrl(url: String): Boolean {
            val trimmed = url.trim()
            if (trimmed.any { it.isWhitespace() }) return false
            return when {
                isValidHttpsUrl(trimmed) -> true
                trimmed.startsWith("mailto:") -> {
                    val email = trimmed.removePrefix("mailto:")
                    email.contains("@") && email.contains(".") && email.length >= 5
                }
                trimmed.startsWith("tel:") -> {
                    trimmed.removePrefix("tel:").count { it.isDigit() } >= 7
                }
                else -> false
            }
        }
    }
}
