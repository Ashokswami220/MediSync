package com.example.medisync.utils

import com.example.medisync.model.KhataEntryType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong
import kotlin.random.Random

object FirestoreIdGenerator {

    private const val SUFFIX_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"

    private fun shortSuffix(length: Int = 3): String {
        return buildString(length) {
            repeat(length) {
                append(SUFFIX_CHARS[Random.nextInt(SUFFIX_CHARS.length)])
            }
        }
    }

    private fun formatTimestamp(timestamp: Long): String {
        val formatter = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return formatter.format(Date(timestamp))
    }

    private fun sanitizeSlug(raw: String, maxLength: Int = 28): String {
        return raw.trim()
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .take(maxLength)
            .ifBlank { "item" }
    }

    /**
     * Custom Document ID for `users/{id}` — canonical E.164 phone number, e.g. "+919876543210".
     */
    fun userDocId(rawPhone: String): String? {
        return PhoneNumberUtils.normalizeToE164(rawPhone)
    }

    /**
     * Custom Document ID for `users/{phone}/khata_entries/{id}`.
     * Example: "20261209_002510_DEBIT_500_k8m"
     */
    fun khataEntryId(
        type: KhataEntryType,
        amount: Double,
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val ts = formatTimestamp(timestamp)
        val amtLabel = if (amount % 1.0 == 0.0) {
            amount.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.2f", amount).replace('.', '_')
        }
        return "${ts}_${type.name}_${amtLabel}_${shortSuffix()}"
    }

    /**
     * Custom Document ID for `uploaded_documents/{id}`.
     * Example: "919876543210_Blood_Test_Report_20261209_002510_x7k"
     */
    fun documentId(
        userPhone: String,
        documentName: String,
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val phoneDigits = PhoneNumberUtils.toWhatsAppDigits(userPhone).ifBlank { "user" }
        val slug = sanitizeSlug(documentName, maxLength = 28)
        val ts = formatTimestamp(timestamp)
        return "${phoneDigits}_${slug}_${ts}_${shortSuffix()}"
    }

    /**
     * Custom readable ID for contacts inside `config/appConfig`.
     * Example: "doctor_dr_sharma_20261209_002510_q2w"
     */
    fun contactId(
        category: String,
        name: String,
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val catSlug = sanitizeSlug(category.lowercase(Locale.US), maxLength = 16)
        val nameSlug = sanitizeSlug(name.lowercase(Locale.US), maxLength = 24)
        return "${catSlug}_${nameSlug}_${formatTimestamp(timestamp)}_${shortSuffix()}"
    }

    /**
     * Custom Document ID for `deletion_requests/{id}`.
     * Example: "919876543210_ACCOUNT_20261209_214500_k8m"
     */
    fun deletionRequestId(
        userPhone: String,
        type: String,
        timestamp: Long = System.currentTimeMillis()
    ): String {
        val phoneDigits = PhoneNumberUtils.toWhatsAppDigits(userPhone).ifBlank { "user" }
        val typeSlug = sanitizeSlug(type.uppercase(Locale.US), maxLength = 12)
        return "${phoneDigits}_${typeSlug}_${formatTimestamp(timestamp)}_${shortSuffix()}"
    }
}
