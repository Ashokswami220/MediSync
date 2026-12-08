package com.example.medisync.repo

import com.example.medisync.model.KhataEntry
import com.example.medisync.model.KhataEntryType
import com.example.medisync.model.KhataSummary
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.math.max

class KhataRepositoryImpl(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : KhataRepository {

    private val usersCollection = firestore.collection("users")

    override fun getEntriesForUser(
        userUid: String,
        previousUids: List<String>
    ): Flow<List<KhataEntry>> = callbackFlow {
        val allUids = (listOf(userUid) + previousUids).filter { it.isNotBlank() }.distinct()
        if (allUids.isEmpty()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val perUidEntries = mutableMapOf<String, List<KhataEntry>>()
        val listeners = mutableListOf<ListenerRegistration>()

        fun emitMerged() {
            val merged = perUidEntries.values
                .flatten()
                .sortedByDescending { it.timestamp }
            trySend(merged)
        }

        allUids.forEach { uid ->
            val listener = usersCollection.document(uid)
                .collection("khata_entries")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        if (uid == userUid) {
                            close(error)
                        }
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            doc.toObject(KhataEntry::class.java)?.copy(
                                id = doc.id,
                                ownerUid = uid
                            )
                        }
                        perUidEntries[uid] = list
                        emitMerged()
                    }
                }
            listeners.add(listener)
        }

        awaitClose {
            listeners.forEach { it.remove() }
        }
    }

    override suspend fun addEntry(
        userUid: String,
        type: KhataEntryType,
        amount: Double,
        note: String,
        paymentMode: String,
        timestamp: Long
    ): Result<KhataEntry> {
        if (amount <= 0.0) {
            return Result.failure(IllegalArgumentException("Amount must be greater than 0"))
        }

        return try {
            val userRef = usersCollection.document(userUid)
            val entryRef = userRef.collection("khata_entries").document()
            val adminUid = auth.currentUser?.uid.orEmpty()
            val adminPhone = auth.currentUser?.phoneNumber.orEmpty()

            val createdEntry = firestore.runTransaction { transaction ->
                val userSnap = transaction.get(userRef)
                val existingKhata = parseKhataSummary(userSnap.get("khata"))

                val newTotalDebit = if (type == KhataEntryType.DEBIT) {
                    existingKhata.totalDebit + amount
                } else {
                    existingKhata.totalDebit
                }
                val newTotalCredit = if (type == KhataEntryType.CREDIT) {
                    existingKhata.totalCredit + amount
                } else {
                    existingKhata.totalCredit
                }
                val newBalance = newTotalDebit - newTotalCredit

                val entry = KhataEntry(
                    id = entryRef.id,
                    ownerUid = userUid,
                    type = type.name,
                    amount = amount,
                    note = note.trim(),
                    paymentMode = if (type == KhataEntryType.CREDIT) paymentMode else "",
                    timestamp = timestamp,
                    balanceAfter = newBalance,
                    createdByUid = adminUid,
                    createdByPhone = adminPhone
                )

                val updatedSummary = KhataSummary(
                    totalDebit = newTotalDebit,
                    totalCredit = newTotalCredit,
                    currentBalance = newBalance,
                    lastTransactionAt = max(existingKhata.lastTransactionAt, timestamp),
                    lastTransactionType = type.name,
                    lastTransactionAmount = amount,
                    hasKhataActivity = true
                )

                transaction.set(entryRef, entry)
                transaction.update(userRef, "khata", updatedSummary)
                entry
            }.await()

            Result.success(createdEntry)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteEntry(
        activeUserUid: String,
        entryOwnerUid: String,
        entryId: String
    ): Result<Unit> {
        return try {
            val activeUserRef = usersCollection.document(activeUserUid)
            val entryRef = usersCollection.document(entryOwnerUid)
                .collection("khata_entries")
                .document(entryId)

            firestore.runTransaction { transaction ->
                val userSnap = transaction.get(activeUserRef)
                val entrySnap = transaction.get(entryRef)
                if (!entrySnap.exists()) return@runTransaction

                val entryAmount = entrySnap.getDouble("amount") ?: 0.0
                val entryTypeStr = entrySnap.getString("type") ?: KhataEntryType.DEBIT.name
                val entryType = runCatching { KhataEntryType.valueOf(entryTypeStr) }
                    .getOrDefault(KhataEntryType.DEBIT)

                val existingKhata = parseKhataSummary(userSnap.get("khata"))
                val newTotalDebit = if (entryType == KhataEntryType.DEBIT) {
                    max(0.0, existingKhata.totalDebit - entryAmount)
                } else {
                    existingKhata.totalDebit
                }
                val newTotalCredit = if (entryType == KhataEntryType.CREDIT) {
                    max(0.0, existingKhata.totalCredit - entryAmount)
                } else {
                    existingKhata.totalCredit
                }
                val newBalance = newTotalDebit - newTotalCredit

                val updatedSummary = existingKhata.copy(
                    totalDebit = newTotalDebit,
                    totalCredit = newTotalCredit,
                    currentBalance = newBalance,
                    hasKhataActivity = true
                )

                transaction.delete(entryRef)
                transaction.update(activeUserRef, "khata", updatedSummary)
            }.await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun activateKhataForUser(userUid: String): Result<Unit> {
        return activateKhataForUsers(listOf(userUid))
    }

    override suspend fun activateKhataForUsers(userUids: List<String>): Result<Unit> {
        val uniqueUids = userUids.filter { it.isNotBlank() }.distinct()
        if (uniqueUids.isEmpty()) return Result.success(Unit)
        return try {
            uniqueUids.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { uid ->
                    batch.update(usersCollection.document(uid), "khata.hasKhataActivity", true)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseKhataSummary(raw: Any?): KhataSummary {
        val map = raw as? Map<*, *> ?: return KhataSummary()
        return KhataSummary(
            totalDebit = (map["totalDebit"] as? Number)?.toDouble() ?: 0.0,
            totalCredit = (map["totalCredit"] as? Number)?.toDouble() ?: 0.0,
            currentBalance = (map["currentBalance"] as? Number)?.toDouble() ?: 0.0,
            lastTransactionAt = (map["lastTransactionAt"] as? Number)?.toLong() ?: 0L,
            lastTransactionType = map["lastTransactionType"] as? String ?: "",
            lastTransactionAmount = (map["lastTransactionAmount"] as? Number)?.toDouble() ?: 0.0,
            hasKhataActivity = map["hasKhataActivity"] as? Boolean ?: false
        )
    }
}
