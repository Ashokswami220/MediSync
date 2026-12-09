package com.example.medisync.repo

import com.example.medisync.model.DeletionRequest
import com.example.medisync.model.DeletionRequestStatus
import com.example.medisync.model.MemberVitals
import com.example.medisync.model.ReportsSummary
import com.example.medisync.utils.FirestoreIdGenerator
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class DeletionRequestRepositoryImpl(
    private val firestore: FirebaseFirestore,
    private val userRepository: UserRepository,
    private val documentRepository: DocumentRepository
) : DeletionRequestRepository {

    private val requestsCollection = firestore.collection("deletion_requests")

    override suspend fun submitRequest(request: DeletionRequest): Result<DeletionRequest> {
        return try {
            val now = System.currentTimeMillis()
            val customId = FirestoreIdGenerator.deletionRequestId(
                userPhone = request.userPhone.ifBlank { request.userUid },
                type = request.type,
                timestamp = now
            )
            val doc = request.copy(
                id = customId,
                status = DeletionRequestStatus.PENDING.name,
                requestedAt = now,
                reviewedAt = 0L,
                reviewedByPhone = "",
                adminNote = ""
            )
            requestsCollection.document(customId).set(doc).await()
            Result.success(doc)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getRequestsForUser(userUid: String): Flow<List<DeletionRequest>> = callbackFlow {
        if (userUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = requestsCollection
            .whereEqualTo("userUid", userUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(DeletionRequest::class.java)?.copy(id = doc.id)
                }.sortedByDescending { it.requestedAt }
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    override suspend fun cancelRequest(requestId: String): Result<Unit> {
        return try {
            requestsCollection.document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getAllRequests(): Flow<List<DeletionRequest>> = callbackFlow {
        val listener = requestsCollection.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents.orEmpty().mapNotNull { doc ->
                doc.toObject(DeletionRequest::class.java)?.copy(id = doc.id)
            }.sortedByDescending { it.requestedAt }
            trySend(list)
        }
        awaitClose { listener.remove() }
    }

    override suspend fun approveDataDeletion(
        request: DeletionRequest,
        adminPhone: String,
        adminNote: String
    ): Result<Unit> {
        return try {
            val uid = request.userUid
            if (uid.isNotBlank()) {
                val clearDocsResult = documentRepository.clearDataForUsers(listOf(uid))
                if (clearDocsResult.isFailure) {
                    return clearDocsResult
                }
                val updates = mapOf<String, Any>(
                    "members" to emptyList<String>(),
                    "bloodType" to "",
                    "bloodPressure" to "",
                    "bloodSugar" to "",
                    "bloodTypeLastUpdated" to 0L,
                    "bloodPressureLastUpdated" to 0L,
                    "bloodSugarLastUpdated" to 0L,
                    "memberVitals" to emptyMap<String, MemberVitals>(),
                    "documents" to emptyList<String>(),
                    "reports" to ReportsSummary()
                )
                val userExists = userRepository.getUserProfileSync(uid).getOrNull() != null
                if (userExists) {
                    val updateRes = userRepository.updateUserProfile(uid, updates)
                    if (updateRes.isFailure) return updateRes
                }
            }

            requestsCollection.document(request.id).update(
                mapOf(
                    "status" to DeletionRequestStatus.APPROVED.name,
                    "reviewedAt" to System.currentTimeMillis(),
                    "reviewedByPhone" to adminPhone,
                    "adminNote" to adminNote.trim()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun approveAccountDeletion(
        request: DeletionRequest,
        adminPhone: String,
        adminNote: String
    ): Result<Unit> {
        return try {
            val uid = request.userUid
            if (uid.isNotBlank()) {
                val clearDocsResult = documentRepository.clearDataForUsers(listOf(uid))
                if (clearDocsResult.isFailure) {
                    return clearDocsResult
                }

                // Delete any khata_entries subcollection docs so no orphan records remain
                try {
                    val entriesSnap = firestore.collection("users")
                        .document(uid)
                        .collection("khata_entries")
                        .get()
                        .await()
                    entriesSnap.documents.chunked(400).forEach { chunk ->
                        val batch = firestore.batch()
                        chunk.forEach { batch.delete(it.reference) }
                        batch.commit().await()
                    }
                } catch (_: Exception) {
                    // Best-effort subcollection cleanup
                }

                val deleteRes = userRepository.deleteUsers(listOf(uid))
                if (deleteRes.isFailure) return deleteRes
            }

            requestsCollection.document(request.id).update(
                mapOf(
                    "status" to DeletionRequestStatus.APPROVED.name,
                    "reviewedAt" to System.currentTimeMillis(),
                    "reviewedByPhone" to adminPhone,
                    "adminNote" to adminNote.trim()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun rejectRequest(
        requestId: String,
        adminPhone: String,
        adminNote: String
    ): Result<Unit> {
        return try {
            requestsCollection.document(requestId).update(
                mapOf(
                    "status" to DeletionRequestStatus.REJECTED.name,
                    "reviewedAt" to System.currentTimeMillis(),
                    "reviewedByPhone" to adminPhone,
                    "adminNote" to adminNote.trim()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
