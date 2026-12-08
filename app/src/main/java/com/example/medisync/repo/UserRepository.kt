package com.example.medisync.repo

import com.example.medisync.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    /** Creates or overwrites a user profile in Firestore at users/{phoneE164}. */
    suspend fun createUserProfile(userProfile: UserProfile): Result<Unit>

    /** Batch creates multiple user profiles in Firestore and local Room cache. */
    suspend fun createUserProfilesBatch(userProfiles: List<UserProfile>): Result<Unit>

    /** Fetches a user profile by custom ID (phoneE164) and observes it for changes. */
    fun getUserProfile(uid: String): Flow<UserProfile?>

    /** Fetches a user profile by custom ID (phoneE164) synchronously from the server. */
    suspend fun getUserProfileSync(uid: String): Result<UserProfile?>

    /** Updates specific fields in an existing user profile. */
    suspend fun updateUserProfile(uid: String, updates: Map<String, Any>): Result<Unit>

    /** Fetches all users from local cache while updating from network. */
    fun getAllUsers(): Flow<List<UserProfile>>

    /** Deletes multiple users from Firestore and local database. */
    suspend fun deleteUsers(uids: List<String>): Result<Unit>

    /** Checks if a user profile exists with the given phone number. */
    suspend fun checkUserExists(phone: String): Boolean

    /** Finds a user profile directly by custom phone-number document ID. */
    suspend fun findUserByPhone(phone: String): UserProfile?
}
