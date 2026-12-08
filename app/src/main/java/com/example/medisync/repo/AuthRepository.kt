package com.example.medisync.repo

import android.app.Activity
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.flow.Flow

sealed interface PhoneAuthEvent {
    data class CodeSent(
        val verificationId: String,
        val resendToken: PhoneAuthProvider.ForceResendingToken
    ) : PhoneAuthEvent

    data class VerificationCompleted(
        val credential: PhoneAuthCredential
    ) : PhoneAuthEvent

    data class VerificationFailed(
        val message: String
    ) : PhoneAuthEvent
}

interface AuthRepository {
    /** Returns the current user synchronously. */
    fun getCurrentUserSync(): FirebaseUser?

    /** Returns the current user's custom Firestore Document ID (canonical E.164 phone), or null if not logged in. */
    fun getCurrentUserUid(): String?

    /** Returns the raw Firebase Auth UID, or null if not logged in. */
    fun getCurrentFirebaseAuthUid(): String?

    /** Starts Firebase Phone Number verification and emits OTP / auto-verification events. */
    fun verifyPhoneNumber(
        activity: Activity,
        phoneNumberE164: String,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null
    ): Flow<PhoneAuthEvent>

    /** Builds a Firebase PhoneAuthCredential from verification ID and 6-digit OTP code. */
    fun buildPhoneCredential(verificationId: String, otpCode: String): PhoneAuthCredential

    /** Signs in with the given Firebase credential. Returns the authenticated user. */
    suspend fun signInWithCredential(credential: AuthCredential): FirebaseUser?

    /** Logs the user out. */
    suspend fun signOut()

    /** Deletes the currently authenticated user from Firebase Auth. */
    suspend fun deleteCurrentUser(): Result<Unit>
}
