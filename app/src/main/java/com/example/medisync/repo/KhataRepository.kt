package com.example.medisync.repo

import com.example.medisync.model.KhataEntry
import com.example.medisync.model.KhataEntryType
import kotlinx.coroutines.flow.Flow

interface KhataRepository {
    /**
     * Observes all Khata ledger entries for a user across their active UID and any claimed placeholder UIDs.
     */
    fun getEntriesForUser(userUid: String, previousUids: List<String> = emptyList()): Flow<List<KhataEntry>>

    /**
     * Atomically records a DEBIT (debt) or CREDIT (received) entry and updates users/{userUid}.khata.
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
     * Atomically deletes a ledger entry and recalculates users/{activeUserUid}.khata totals.
     */
    suspend fun deleteEntry(
        activeUserUid: String,
        entryOwnerUid: String,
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
