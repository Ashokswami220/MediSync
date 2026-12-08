package com.example.medisync.repo

import androidx.room.withTransaction
import com.example.medisync.data.local.room.MediSyncDatabase
import com.example.medisync.data.local.room.UserDao
import com.example.medisync.data.local.room.UserEntity
import com.example.medisync.model.UserProfile
import com.example.medisync.utils.PhoneNumberUtils
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class UserRepositoryImpl(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val userDao: UserDao,
    private val db: MediSyncDatabase
) : UserRepository {

    private val usersCollection = firestore.collection("users")

    override suspend fun createUserProfile(userProfile: UserProfile): Result<Unit> {
        return try {
            usersCollection.document(userProfile.uid)
                .set(userProfile)
                .await()
            userDao.insertUsers(listOf(UserEntity.fromUserProfile(userProfile)))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createUserProfilesBatch(userProfiles: List<UserProfile>): Result<Unit> {
        if (userProfiles.isEmpty()) return Result.success(Unit)
        return try {
            // Firestore WriteBatch limit is 500 operations; chunk safely at 400
            userProfiles.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { profile ->
                    batch.set(usersCollection.document(profile.uid), profile)
                }
                batch.commit().await()
            }
            db.withTransaction {
                userDao.insertUsers(userProfiles.map { UserEntity.fromUserProfile(it) })
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getUserProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val listenerRegistration = usersCollection.document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val profile = snapshot.toObject(UserProfile::class.java)
                    val isPlaceholder =
                        snapshot.getBoolean("isPlaceholder") ?: snapshot.getBoolean("placeholder")
                        ?: false
                    trySend(profile?.copy(uid = snapshot.id, isPlaceholder = isPlaceholder))
                } else {
                    trySend(null)
                }
            }
        awaitClose { listenerRegistration.remove() }
    }

    override suspend fun getUserProfileSync(uid: String): Result<UserProfile?> {
        return try {
            val snapshot = usersCollection.document(uid)
                .get()
                .await()
            if (snapshot.exists()) {
                val isPlaceholder =
                    snapshot.getBoolean("isPlaceholder") ?: snapshot.getBoolean("placeholder")
                    ?: false
                Result.success(
                    snapshot.toObject(UserProfile::class.java)
                        ?.copy(uid = snapshot.id, isPlaceholder = isPlaceholder)
                )
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateUserProfile(uid: String, updates: Map<String, Any>): Result<Unit> {
        return try {
            usersCollection.document(uid)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getAllUsers(): Flow<List<UserProfile>> = channelFlow {
        val listenerRegistration = usersCollection.addSnapshotListener { snapshot, error ->
            if (error != null) {
                android.util.Log.e("UserRepositoryImpl", "Error listening to users", error)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                launch {
                    try {
                        val profiles = snapshot.documents.mapNotNull { doc ->
                            try {
                                val profile = doc.toObject(UserProfile::class.java)
                                val isPlaceholder =
                                    doc.getBoolean("isPlaceholder") ?: doc.getBoolean("placeholder")
                                    ?: false
                                profile?.copy(uid = doc.id, isPlaceholder = isPlaceholder)
                            } catch (e: Exception) {
                                android.util.Log.e(
                                    "UserRepositoryImpl", "Error mapping user document ${doc.id}", e
                                )
                                null
                            }
                        }
                        db.withTransaction {
                            userDao.deleteAllUsers()
                            userDao.insertUsers(profiles.map { UserEntity.fromUserProfile(it) })
                        }
                    } catch (e: Exception) {
                        android.util.Log.e(
                            "UserRepositoryImpl", "Error transacting users from Firestore", e
                        )
                    }
                }
            }
        }

        launch {
            userDao.getAllUsers()
                .collect { entities ->
                    send(entities.map { it.toUserProfile() })
                }
        }

        awaitClose {
            listenerRegistration.remove()
        }
    }

    override suspend fun deleteUsers(uids: List<String>): Result<Unit> {
        return try {
            val batch = firestore.batch()
            uids.forEach { uid ->
                batch.delete(usersCollection.document(uid))
            }
            batch.commit()
                .await()

            db.withTransaction {
                userDao.deleteUsersByUids(uids)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun checkUserExists(phone: String): Boolean {
        return findUserByPhone(phone) != null
    }

    override suspend fun findUserByPhone(phone: String): UserProfile? {
        return try {
            val variants = PhoneNumberUtils.lookupVariants(phone)
            if (variants.isEmpty()) return null

            val query = usersCollection
                .whereIn("phoneNumber", variants)
                .get()
                .await()

            // Prefer active registered user over placeholder; ignore already-claimed stale placeholders
            var fallbackPlaceholder: UserProfile? = null
            for (doc in query.documents) {
                val isPlaceholder =
                    doc.getBoolean("isPlaceholder") ?: doc.getBoolean("placeholder") ?: false
                val claimedByUid = doc.getString("claimedByUid")
                val profile = doc.toObject(UserProfile::class.java)
                    ?.copy(uid = doc.id, isPlaceholder = isPlaceholder) ?: continue

                if (!isPlaceholder) {
                    return profile
                }

                val isClaimerAlive = if (!claimedByUid.isNullOrBlank()) {
                    try {
                        usersCollection.document(claimedByUid).get().await().exists()
                    } catch (_: Exception) {
                        false
                    }
                } else {
                    false
                }

                if (!isClaimerAlive && fallbackPlaceholder == null) {
                    fallbackPlaceholder = profile
                }
            }
            fallbackPlaceholder
        } catch (e: Exception) {
            android.util.Log.e("MediSync", "findUserByPhone FAILED for: '$phone'", e)
            null
        }
    }

    override suspend fun findPlaceholder(phone: String): UserProfile? {
        return try {
            val variants = PhoneNumberUtils.lookupVariants(phone)
            if (variants.isEmpty()) return null

            android.util.Log.d("MediSync", "findPlaceholder searching variants: $variants")

            val phoneQuery = usersCollection
                .whereIn("phoneNumber", variants)
                .get()
                .await()

            for (doc in phoneQuery.documents) {
                val isPlaceholder =
                    doc.getBoolean("isPlaceholder") ?: doc.getBoolean("placeholder") ?: false
                val claimedByUid = doc.getString("claimedByUid")
                if (isPlaceholder) {
                    val isClaimerAlive = if (!claimedByUid.isNullOrBlank()) {
                        try {
                            usersCollection.document(claimedByUid).get().await().exists()
                        } catch (_: Exception) {
                            false
                        }
                    } else {
                        false
                    }

                    if (!isClaimerAlive) {
                        android.util.Log.d("MediSync", "Matched placeholder ${doc.id}")
                        return doc.toObject(UserProfile::class.java)
                            ?.copy(uid = doc.id, isPlaceholder = true)
                    }
                }
            }
            null
        } catch (e: Exception) {
            android.util.Log.e("MediSync", "findPlaceholder FAILED for: '$phone'", e)
            null
        }
    }

    override suspend fun claimPlaceholder(
        placeholderUid: String,
        realUserUid: String,
        realUserName: String,
        verifiedPhoneE164: String
    ): Result<Unit> {
        return try {
            android.util.Log.d(
                "MediSync", "Claiming placeholder $placeholderUid -> $realUserUid ($realUserName)"
            )

            // 1. Mark placeholder as claimed
            try {
                usersCollection.document(placeholderUid)
                    .update("claimedByUid", realUserUid)
                    .await()
            } catch (e: Exception) {
                android.util.Log.w("MediSync", "Could not mark claimedByUid: ${e.message}")
            }

            // 2. Re-link documents belonging to placeholderUid or verifiedPhoneE164
            val docsToUpdate = linkedMapOf<String, com.google.firebase.firestore.DocumentReference>()

            try {
                val byUid = firestore.collection("uploaded_documents")
                    .whereEqualTo("linkedUserUid", placeholderUid)
                    .get()
                    .await()
                byUid.documents.forEach { docsToUpdate[it.id] = it.reference }
            } catch (e: Exception) {
                android.util.Log.w("MediSync", "Query docs by placeholderUid failed: ${e.message}")
            }

            if (verifiedPhoneE164.isNotBlank()) {
                val variants = PhoneNumberUtils.lookupVariants(verifiedPhoneE164)
                if (variants.isNotEmpty()) {
                    try {
                        val byPhone = firestore.collection("uploaded_documents")
                            .whereIn("linkedUserPhone", variants)
                            .get()
                            .await()
                        byPhone.documents
                            .filter { it.getString("linkedUserUid") != realUserUid }
                            .forEach { docsToUpdate[it.id] = it.reference }
                    } catch (e: Exception) {
                        android.util.Log.w("MediSync", "Query docs by phone failed: ${e.message}")
                    }
                }
            }

            if (docsToUpdate.isNotEmpty()) {
                val batch = firestore.batch()
                docsToUpdate.values.forEach { ref ->
                    batch.update(
                        ref,
                        mapOf(
                            "linkedUserUid" to realUserUid,
                            "linkedUser" to realUserName
                        )
                    )
                }
                batch.commit().await()
                android.util.Log.d("MediSync", "Transferred ${docsToUpdate.size} documents")
            }

            // 3. Delete placeholder parent doc (subcollection khata_entries stays intact for merged history)
            try {
                usersCollection.document(placeholderUid)
                    .delete()
                    .await()
                db.withTransaction { userDao.deleteUsersByUids(listOf(placeholderUid)) }
            } catch (deleteEx: Exception) {
                android.util.Log.w(
                    "MediSync", "Could not delete placeholder doc: ${deleteEx.message}"
                )
            }

            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("MediSync", "claimPlaceholder FAILED", e)
            Result.failure(e)
        }
    }
}
