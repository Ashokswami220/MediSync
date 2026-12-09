package com.example.medisync.repo

import com.example.medisync.model.KhataEntry
import com.example.medisync.model.KhataEntryType
import com.example.medisync.model.KhataSummary
import com.example.medisync.utils.FirestoreIdGenerator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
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

    override fun getEntriesForUser(userUid: String): Flow<List<KhataEntry>> = callbackFlow {
        if (userUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val listener = usersCollection.document(userUid)
            .collection("khata_entries")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val entries = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(KhataEntry::class.java)?.copy(
                            id = doc.id,
                            ownerUid = userUid
                        )
                    }.sortedByDescending { it.timestamp }
                    trySend(entries)
                }
            }

        awaitClose { listener.remove() }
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
            val customEntryId = FirestoreIdGenerator.khataEntryId(type, amount, timestamp)
            val entryRef = userRef.collection("khata_entries").document(customEntryId)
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
                    hasKhataActivity = true,
                    entryCount = existingKhata.entryCount + 1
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
        userUid: String,
        entryId: String
    ): Result<Unit> {
        return try {
            val userRef = usersCollection.document(userUid)
            val entryRef = userRef.collection("khata_entries").document(entryId)

            firestore.runTransaction { transaction ->
                val userSnap = transaction.get(userRef)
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
                    hasKhataActivity = true,
                    entryCount = max(0, existingKhata.entryCount - 1)
                )

                transaction.delete(entryRef)
                transaction.update(userRef, "khata", updatedSummary)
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
            hasKhataActivity = map["hasKhataActivity"] as? Boolean ?: false,
            entryCount = (map["entryCount"] as? Number)?.toInt() ?: 0
        )
    }
}
