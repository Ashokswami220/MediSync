package com.example.medisync.repo

import com.cloudinary.android.MediaManager.get
import com.example.medisync.model.DocumentMetadata
import com.example.medisync.utils.FirestoreIdGenerator
import com.example.medisync.utils.PhoneNumberUtils
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DocumentRepositoryImpl(private val firestore: FirebaseFirestore) : DocumentRepository {

    override suspend fun saveDocumentMetadata(
        documentName: String,
        fileUrl: String,
        linkedUser: String,
        linkedUserUid: String,
        linkedUserPhone: String,
        linkedMember: String,
        publicId: String,
        resourceType: String,
        uploaderPhone: String
    ): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val normalizedPhone = PhoneNumberUtils.normalizeToE164(linkedUserPhone)
                ?: PhoneNumberUtils.normalizeToE164(linkedUserUid)
                ?: linkedUserPhone
            val resolvedUserId = normalizedPhone.ifBlank { linkedUserUid }
            val customDocId = FirestoreIdGenerator.documentId(resolvedUserId, documentName, now)
            val docRef = firestore.collection("uploaded_documents").document(customDocId)

            val documentData = DocumentMetadata(
                id = docRef.id,
                documentName = documentName,
                fileUrl = fileUrl,
                linkedUser = linkedUser,
                linkedUserUid = resolvedUserId,
                linkedUserPhone = normalizedPhone,
                linkedMember = linkedMember,
                uploadedAt = now,
                publicId = publicId,
                resourceType = resourceType,
                uploaderPhone = uploaderPhone
            )

            docRef.set(documentData).await()

            // Sync embedded reports sub-model on unified users/{phoneId} (best-effort)
            if (resolvedUserId.isNotBlank()) {
                try {
                    firestore.collection("users")
                        .document(resolvedUserId)
                        .update(
                            mapOf(
                                "reports.totalCount" to FieldValue.increment(1),
                                "reports.lastReportName" to documentName,
                                "reports.lastReportAt" to now,
                                "reports.documentIds" to FieldValue.arrayUnion(docRef.id)
                            )
                        )
                        .await()
                } catch (_: Exception) {
                    // Best-effort summary sync
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getDocuments(userUid: String?): Flow<List<DocumentMetadata>> = callbackFlow {
        val listeners = mutableListOf<ListenerRegistration>()

        if (userUid != null) {
            try {
                val normalizedId = PhoneNumberUtils.normalizeToE164(userUid) ?: userUid
                val lookupIds = listOf(userUid, normalizedId).filter { it.isNotBlank() }.distinct()

                var docsByUid: List<DocumentMetadata> = emptyList()
                var docsByPhone: List<DocumentMetadata> = emptyList()

                fun emitMerged() {
                    val merged = LinkedHashMap<String, DocumentMetadata>()
                    docsByUid.forEach { merged[it.id] = it }
                    docsByPhone.forEach { merged[it.id] = it }
                    trySend(merged.values.sortedByDescending { it.uploadedAt })
                }

                val uidQuery = if (lookupIds.size == 1) {
                    firestore.collection("uploaded_documents")
                        .whereEqualTo("linkedUserUid", lookupIds.first())
                } else {
                    firestore.collection("uploaded_documents")
                        .whereIn("linkedUserUid", lookupIds)
                }

                val uidListener = uidQuery
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            close(error)
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            docsByUid = snapshot.documents.mapNotNull { doc ->
                                doc.toObject(DocumentMetadata::class.java)?.copy(id = doc.id)
                            }
                            emitMerged()
                        }
                    }
                listeners.add(uidListener)

                if (normalizedId.startsWith("+")) {
                    val phoneListener = firestore.collection("uploaded_documents")
                        .whereEqualTo("linkedUserPhone", normalizedId)
                        .addSnapshotListener { snapshot, error ->
                            if (error != null) return@addSnapshotListener
                            if (snapshot != null) {
                                docsByPhone = snapshot.documents.mapNotNull { doc ->
                                    doc.toObject(DocumentMetadata::class.java)?.copy(id = doc.id)
                                }
                                emitMerged()
                            }
                        }
                    listeners.add(phoneListener)
                }
            } catch (e: Exception) {
                close(e)
            }
        } else {
            val allListener = firestore.collection("uploaded_documents")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val documents = snapshot.documents.mapNotNull { doc ->
                            doc.toObject(DocumentMetadata::class.java)?.copy(id = doc.id)
                        }.sortedByDescending { it.uploadedAt }
                        trySend(documents)
                    }
                }
            listeners.add(allListener)
        }

        awaitClose {
            listeners.forEach { it.remove() }
        }
    }

    override suspend fun clearDataForUsers(uids: List<String>): Result<Unit> {
        return try {
            val batch = firestore.batch()
            for (uid in uids) {
                val snapshot = firestore.collection("uploaded_documents")
                    .whereEqualTo("linkedUserUid", uid)
                    .get()
                    .await()
                for (doc in snapshot.documents) {
                    destroyFromCloudinary(doc)
                    batch.delete(doc.reference)
                }
            }
            batch.commit()
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteDocument(docId: String): Result<Unit> {
        return try {
            val doc = firestore.collection("uploaded_documents")
                .document(docId)
                .get()
                .await()
            val linkedUid = doc.getString("linkedUserUid").orEmpty()
            destroyFromCloudinary(doc)
            firestore.collection("uploaded_documents")
                .document(docId)
                .delete()
                .await()

            if (linkedUid.isNotBlank()) {
                try {
                    firestore.collection("users")
                        .document(linkedUid)
                        .update(
                            mapOf(
                                "reports.totalCount" to FieldValue.increment(-1),
                                "reports.documentIds" to FieldValue.arrayRemove(docId)
                            )
                        )
                        .await()
                } catch (_: Exception) {
                    // Best-effort summary sync
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun destroyFromCloudinary(doc: DocumentSnapshot) {
        var publicId = doc.getString("publicId")
        var resourceType = doc.getString("resourceType") ?: "image"

        if (publicId.isNullOrEmpty()) {
            val fileUrl = doc.getString("fileUrl") ?: ""
            if (fileUrl.isNotEmpty()) {
                resourceType = if (fileUrl.contains("/raw/")) "raw" else "image"
                val uploadIndex = fileUrl.indexOf("/upload/")
                if (uploadIndex != -1) {
                    val pathAfterUpload = fileUrl.substring(uploadIndex + 8)
                    val slashIndex = pathAfterUpload.indexOf("/")
                    if (slashIndex != -1) {
                        val fullPath = pathAfterUpload.substring(slashIndex + 1)
                        publicId = if (resourceType == "image") {
                            val lastDot = fullPath.lastIndexOf(".")
                            if (lastDot != -1) fullPath.substring(0, lastDot) else fullPath
                        } else {
                            fullPath
                        }
                    }
                }
            }
        }

        if (!publicId.isNullOrEmpty()) {
            try {
                withContext(Dispatchers.IO) {
                    get().cloudinary.uploader()
                        .destroy(
                            publicId,
                            mapOf("resource_type" to resourceType)
                        )
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }

    override suspend fun incrementReportOpenCount(): Result<Unit> {
        return try {
            val docRef = firestore.collection("system")
                .document("stats")
            val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val today = formatter.format(Date())

            firestore.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (snapshot.exists()) {
                    val lastDate = snapshot.getString("lastOpenedDate") ?: ""
                    val currentTotal = snapshot.getLong("reportsOpenedCount") ?: 0L
                    var currentToday = snapshot.getLong("reportsOpenedTodayCount") ?: 0L

                    if (lastDate == today) {
                        currentToday += 1
                    } else {
                        currentToday = 1
                    }

                    transaction.update(docRef, "reportsOpenedCount", currentTotal + 1)
                    transaction.update(docRef, "reportsOpenedTodayCount", currentToday)
                    transaction.update(docRef, "lastOpenedDate", today)
                } else {
                    transaction.set(
                        docRef, hashMapOf(
                            "reportsOpenedCount" to 1L,
                            "reportsOpenedTodayCount" to 1L,
                            "lastOpenedDate" to today
                        )
                    )
                }
            }
                .await()
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    override fun getReportOpenCount(): Flow<ReportStats> = callbackFlow {
        val listener = firestore.collection("system")
            .document("stats")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(ReportStats())
                    return@addSnapshotListener
                }

                val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val today = formatter.format(Date())

                val lastDate = snapshot?.getString("lastOpenedDate") ?: ""
                val totalCount = snapshot?.getLong("reportsOpenedCount") ?: 0L
                val todayCount =
                    if (lastDate == today) (snapshot?.getLong("reportsOpenedTodayCount")
                        ?: 0L) else 0L

                trySend(ReportStats(totalOpened = totalCount, todayOpened = todayCount))
            }
        awaitClose { listener.remove() }
    }

    override fun getTotalReportsCount(): Flow<Long> = flow {
        try {
            val snapshot = firestore.collection("uploaded_documents")
                .count()
                .get(AggregateSource.SERVER)
                .await()
            emit(snapshot.count)
        } catch (_: Exception) {
            emit(0L)
        }
    }
}
