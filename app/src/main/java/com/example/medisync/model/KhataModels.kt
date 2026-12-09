package com.example.medisync.model

import com.google.firebase.firestore.Exclude

enum class KhataEntryType {
    DEBIT,  // Debt / Udhaar ("You Gave")
    CREDIT  // Payment Received / Jama ("You Got")
}

enum class PaymentMode(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    OTHER("Other")
}

/**
 * Embedded sub-model stored inside UserProfile (users/{uid}.khata).
 * Gives instant access to totals for both Admin Khata list and User Settings screen.
 */
data class KhataSummary(
    val totalDebit: Double = 0.0,
    val totalCredit: Double = 0.0,
    val currentBalance: Double = 0.0, // totalDebit - totalCredit (>0 = Due, 0 = Settled, <0 = Advance)
    val lastTransactionAt: Long = 0L,
    val lastTransactionType: String = "",
    val lastTransactionAmount: Double = 0.0,
    val hasKhataActivity: Boolean = false,
    val entryCount: Int = 0
)

/**
 * Embedded sub-model stored inside UserProfile (users/{uid}.reports).
 */
data class ReportsSummary(
    val totalCount: Int = 0,
    val lastReportName: String = "",
    val lastReportAt: Long = 0L,
    val documentIds: List<String> = emptyList()
)

/**
 * Individual transaction row stored in subcollection users/{uid}/khata_entries/{entryId}.
 */
data class KhataEntry(
    val id: String = "",
    val ownerUid: String = "",
    val type: String = KhataEntryType.DEBIT.name,
    val amount: Double = 0.0,
    val note: String = "",
    val paymentMode: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val balanceAfter: Double = 0.0,
    val createdByUid: String = "",
    val createdByPhone: String = ""
) {
    @Exclude
    fun resolvedType(): KhataEntryType =
        runCatching { KhataEntryType.valueOf(type) }.getOrDefault(KhataEntryType.DEBIT)
}
