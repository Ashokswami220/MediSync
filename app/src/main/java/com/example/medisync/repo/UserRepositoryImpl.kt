package com.example.medisync.repo

import androidx.room.withTransaction
import com.example.medisync.data.local.room.MediSyncDatabase
import com.example.medisync.data.local.room.UserDao
import com.example.medisync.data.local.room.UserEntity
import com.example.medisync.model.UserProfile
import com.example.medisync.utils.FirestoreIdGenerator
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
            val docId = FirestoreIdGenerator.userDocId(userProfile.phoneNumber)
                ?: userProfile.uid
            val normalizedProfile = userProfile.copy(
                uid = docId,
                phoneNumber = docId
            )
            usersCollection.document(docId)
                .set(normalizedProfile)
                .await()
            userDao.insertUsers(listOf(UserEntity.fromUserProfile(normalizedProfile)))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createUserProfilesBatch(userProfiles: List<UserProfile>): Result<Unit> {
        if (userProfiles.isEmpty()) return Result.success(Unit)
        return try {
            val normalizedProfiles = userProfiles.map { profile ->
                val docId = FirestoreIdGenerator.userDocId(profile.phoneNumber) ?: profile.uid
                profile.copy(uid = docId, phoneNumber = docId)
            }.distinctBy { it.uid }

            // Firestore WriteBatch limit is 500 operations; chunk safely at 400
            normalizedProfiles.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { profile ->
                    batch.set(usersCollection.document(profile.uid), profile)
                }
                batch.commit().await()
            }
            db.withTransaction {
                userDao.insertUsers(normalizedProfiles.map { UserEntity.fromUserProfile(it) })
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getUserProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        if (uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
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
        if (uid.isBlank()) return Result.success(null)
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
        if (uids.isEmpty()) return Result.success(Unit)
        return try {
            // Delete `khata_entries` subcollection documents first so no orphaned
            // subcollection records remain under `users/{uid}` in Firestore.
            // (Server-side `cleanupOnUserDeleted` Cloud Function also guarantees cleanup
            // and removes the user's Firebase Authentication login.)
            for (uid in uids) {
                try {
                    val entriesSnap = usersCollection.document(uid)
                        .collection("khata_entries")
                        .get()
                        .await()
                    entriesSnap.documents.chunked(400).forEach { chunk ->
                        val subBatch = firestore.batch()
                        chunk.forEach { subBatch.delete(it.reference) }
                        subBatch.commit().await()
                    }
                } catch (_: Exception) {
                    // Server-side `cleanupOnUserDeleted` will finish subcollection cleanup
                }
            }

            uids.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { uid ->
                    batch.delete(usersCollection.document(uid))
                }
                batch.commit().await()
            }

            db.withTransaction {
                userDao.deleteUsersByUids(uids)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun checkUserExists(phone: String): Boolean {
        val docId = FirestoreIdGenerator.userDocId(phone) ?: return false
        return try {
            usersCollection.document(docId).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun findUserByPhone(phone: String): UserProfile? {
        val docId = FirestoreIdGenerator.userDocId(phone) ?: return null
        return try {
            val snapshot = usersCollection.document(docId).get().await()
            if (!snapshot.exists()) return null
            val isPlaceholder =
                snapshot.getBoolean("isPlaceholder") ?: snapshot.getBoolean("placeholder") ?: false
            snapshot.toObject(UserProfile::class.java)
                ?.copy(uid = snapshot.id, isPlaceholder = isPlaceholder)
        } catch (e: Exception) {
            android.util.Log.e("MediSync", "findUserByPhone FAILED for: '$phone'", e)
            null
        }
    }
}
