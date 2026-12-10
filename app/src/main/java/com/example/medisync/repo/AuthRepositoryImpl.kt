package com.example.medisync.repo

import android.app.Activity
import android.util.Log
import com.example.medisync.utils.FirestoreIdGenerator
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

class AuthRepositoryImpl(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : AuthRepository {

    override fun getCurrentUserSync(): FirebaseUser? {
        return auth.currentUser
    }

    override fun getCurrentUserUid(): String? {
        val user = auth.currentUser ?: return null
        val phone = user.phoneNumber.orEmpty()
        return FirestoreIdGenerator.userDocId(phone) ?: user.uid
    }

    override fun getCurrentFirebaseAuthUid(): String? {
        return auth.currentUser?.uid
    }

    override fun verifyPhoneNumber(
        activity: Activity,
        phoneNumberE164: String,
        resendToken: PhoneAuthProvider.ForceResendingToken?
    ): Flow<PhoneAuthEvent> = callbackFlow {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Log.d("AuthRepositoryImpl", "Phone verification completed automatically")
                trySend(PhoneAuthEvent.VerificationCompleted(credential))
            }

            override fun onVerificationFailed(e: FirebaseException) {
                Log.e("AuthRepositoryImpl", "Phone verification failed for $phoneNumberE164", e)
                val friendlyMessage = when (e) {
                    is FirebaseTooManyRequestsException ->
                        "Too many OTP requests for this number. Please wait a few minutes and try again."
                    is FirebaseAuthInvalidCredentialsException ->
                        "Invalid phone number format. Please check and try again."
                    is FirebaseAuthMissingActivityForRecaptchaException ->
                        "Verification cancelled. Please try again."
                    else -> {
                        val raw = e.localizedMessage.orEmpty()
                        when {
                            raw.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
                                "Firebase Blaze plan is required to send real SMS OTPs."
                            raw.contains("TOO_MANY_REQUESTS", ignoreCase = true) ||
                                raw.contains("blocked all requests", ignoreCase = true) ->
                                "Too many OTP attempts on this device. Please wait a while before retrying."
                            raw.contains("APP_NOT_AUTHORIZED", ignoreCase = true) ||
                                raw.contains("not authorized", ignoreCase = true) ->
                                "App SHA-256 fingerprint is not authorized in Firebase Console."
                            raw.isNotBlank() -> raw
                            else -> "Phone verification failed. Please try again."
                        }
                    }
                }
                trySend(PhoneAuthEvent.VerificationFailed(friendlyMessage))
                close()
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                Log.d("AuthRepositoryImpl", "OTP code sent for $phoneNumberE164")
                trySend(PhoneAuthEvent.CodeSent(verificationId, token))
            }

            override fun onCodeAutoRetrievalTimeOut(verificationId: String) {
                Log.d("AuthRepositoryImpl", "Auto-retrieval timed out for verificationId=$verificationId")
            }
        }

        val optionsBuilder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phoneNumberE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (resendToken != null) {
            optionsBuilder.setForceResendingToken(resendToken)
        }

        PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
        awaitClose { }
    }

    override fun buildPhoneCredential(
        verificationId: String,
        otpCode: String
    ): PhoneAuthCredential {
        return PhoneAuthProvider.getCredential(verificationId, otpCode)
    }

    override suspend fun signInWithCredential(credential: AuthCredential): FirebaseUser? {
        val result = auth.signInWithCredential(credential)
            .await()
        return result.user
    }

    override suspend fun signOut() {
        val currentPhone = auth.currentUser?.phoneNumber.orEmpty()
        val userDocId = FirestoreIdGenerator.userDocId(currentPhone)
        if (!userDocId.isNullOrBlank()) {
            // Clear this device's FCM token before signing out so another user or Admin
            // signing in on this phone does not receive the previous user's notifications.
            withTimeoutOrNull(2000L) {
                runCatching {
                    FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(userDocId)
                        .update("fcmToken", "")
                        .await()
                }
            }
        }
        auth.signOut()
    }

    override suspend fun deleteCurrentUser(): Result<Unit> {
        return try {
            auth.currentUser?.delete()
                ?.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
