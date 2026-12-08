package com.example.medisync.repo

import com.example.medisync.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    /** Creates or overwrites a user profile in Firestore. */
    suspend fun createUserProfile(userProfile: UserProfile): Result<Unit>

    /** Batch creates multiple user profiles in Firestore and local Room cache. */
    suspend fun createUserProfilesBatch(userProfiles: List<UserProfile>): Result<Unit>

    /** Fetches a user profile by UID and observes it for changes. */
    fun getUserProfile(uid: String): Flow<UserProfile?>

    /** Fetches a user profile by UID synchronously from the server. */
    suspend fun getUserProfileSync(uid: String): Result<UserProfile?>

    /** Updates specific fields in an existing user profile. */
    suspend fun updateUserProfile(uid: String, updates: Map<String, Any>): Result<Unit>

    /** Fetches all users from local cache while updating from network. */
    fun getAllUsers(): Flow<List<UserProfile>>

    /** Deletes multiple users from Firestore and local database. */
    suspend fun deleteUsers(uids: List<String>): Result<Unit>

    /** Checks if an active user or unclaimed placeholder already exists with the given phone number. */
    suspend fun checkUserExists(phone: String): Boolean

    /** Finds an existing active user or unclaimed placeholder matching the given phone number. */
    suspend fun findUserByPhone(phone: String): UserProfile?

    /** Finds an unclaimed placeholder user by phone number (supports E.164 & legacy 10-digit). */
    suspend fun findPlaceholder(phone: String): UserProfile?

    /** Claims a placeholder: marks claimed, transfers documents to real user UID, and deletes placeholder doc. */
    suspend fun claimPlaceholder(
        placeholderUid: String,
        realUserUid: String,
        realUserName: String,
        verifiedPhoneE164: String = ""
    ): Result<Unit>
}
