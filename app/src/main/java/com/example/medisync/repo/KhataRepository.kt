package com.example.medisync.repo

import com.example.medisync.model.KhataEntry
import com.example.medisync.model.KhataEntryType
import kotlinx.coroutines.flow.Flow

interface KhataRepository {
    /**
     * Observes all Khata ledger entries for a user at users/{phoneId}/khata_entries.
     */
    fun getEntriesForUser(userUid: String): Flow<List<KhataEntry>>

    /**
     * Atomically records a DEBIT (debt) or CREDIT (received) entry with a custom readable ID
     * and updates users/{phoneId}.khata.
     */
    suspend fun addEntry(
        userUid: String,
        type: KhataEntryType,
        amount: Double,
        note: String,
        paymentMode: String = "",
        timestamp: Long = System.currentTimeMillis()
    ): Result<KhataEntry>

    /**
     * Atomically deletes a ledger entry and recalculates users/{phoneId}.khata totals.
     */
    suspend fun deleteEntry(
        userUid: String,
        entryId: String
    ): Result<Unit>

    /**
     * Marks an existing patient profile as active in Khata without duplicating the user document.
     */
    suspend fun activateKhataForUser(userUid: String): Result<Unit>

    /**
     * Batch-activates Khata on multiple existing patient profiles in Firestore.
     */
    suspend fun activateKhataForUsers(userUids: List<String>): Result<Unit>
}
