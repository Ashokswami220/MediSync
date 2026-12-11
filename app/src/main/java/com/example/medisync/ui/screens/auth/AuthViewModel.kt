package com.example.medisync.ui.screens.auth

import android.app.Activity
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medisync.data.SettingsManager
import com.example.medisync.model.UserProfile
import com.example.medisync.model.UserRole
import com.example.medisync.repo.AuthRepository
import com.example.medisync.repo.PhoneAuthEvent
import com.example.medisync.repo.UserRepository
import com.example.medisync.utils.FirestoreIdGenerator
import com.example.medisync.utils.OtpCooldownPolicy
import com.example.medisync.utils.PhoneNumberUtils
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

sealed class AuthState {
    object Idle : AuthState()
    object Loading : AuthState()
    object NeedsInfo : AuthState()
    object Success : AuthState()
    object LoggedOut : AuthState()
    data class Error(val message: String) : AuthState()
}

data class OtpSession(
    val phoneE164: String,
    val verificationId: String,
    val resendSecondsLeft: Int = 60
)

class AuthViewModel(
    private val authRepo: AuthRepository,
    private val userRepo: UserRepository,
    private val settingsManager: SettingsManager
) : ViewModel() {

    private val _authState = MutableStateFlow<AuthState>(AuthState.Idle)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _otpSession = MutableStateFlow<OtpSession?>(null)
    val otpSession: StateFlow<OtpSession?> = _otpSession.asStateFlow()

    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var verificationJob: Job? = null
    private var signInJob: Job? = null
    private var resendTimerJob: Job? = null

    fun checkInitialAuthState() {
        if (_authState.value != AuthState.Idle) return
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            try {
                val currentUser = authRepo.getCurrentUserSync()
                if (currentUser != null) {
                    handleAuthenticatedUser(currentUser, fromInitialCheck = true)
                } else {
                    _authState.value = AuthState.LoggedOut
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _authState.value = AuthState.Error(e.message ?: "Failed to check auth state")
            }
        }
    }

    fun resetState() {
        _authState.value = AuthState.Idle
    }

    fun changePhoneNumber() {
        verificationJob?.cancel()
        signInJob?.cancel()
        resendTimerJob?.cancel()
        resendToken = null
        _otpSession.value = null
        _authState.value = AuthState.Idle
    }

    fun signOut() {
        verificationJob?.cancel()
        signInJob?.cancel()
        resendTimerJob?.cancel()
        resendToken = null
        _otpSession.value = null
        _authState.value = AuthState.LoggedOut
        viewModelScope.launch {
            authRepo.signOut()
            settingsManager.setHasCompletedProfile(false)
        }
    }

    fun sendOtp(activity: Activity, rawPhone: String) {
        val e164 = PhoneNumberUtils.normalizeToE164(rawPhone)
        if (e164 == null) {
            _authState.value = AuthState.Error("Please enter a valid 10-digit phone number")
            return
        }
        viewModelScope.launch {
            val record = settingsManager.getOtpCooldownRecord(e164)
            val active = OtpCooldownPolicy.activeCooldown(record, System.currentTimeMillis())
            if (active.remainingSeconds > 0L) {
                _authState.value = AuthState.Error(
                    OtpCooldownPolicy.buildCooldownMessage(
                        remainingSeconds = active.remainingSeconds,
                        isLoginLimit = active.isLoginLimit
                    )
                )
                return@launch
            }
            resendToken = null
            startPhoneVerification(activity, e164, token = null)
        }
    }

    fun resendOtp(activity: Activity) {
        val session = _otpSession.value ?: return
        if (session.resendSecondsLeft > 0) {
            _authState.value = AuthState.Error(
                OtpCooldownPolicy.buildCooldownMessage(session.resendSecondsLeft.toLong())
            )
            return
        }
        viewModelScope.launch {
            val record = settingsManager.getOtpCooldownRecord(session.phoneE164)
            val active = OtpCooldownPolicy.activeCooldown(record, System.currentTimeMillis())
            if (active.remainingSeconds > 0L) {
                _otpSession.value = _otpSession.value?.copy(
                    resendSecondsLeft = active.remainingSeconds.toInt()
                )
                startResendCountdown(active.remainingSeconds.toInt())
                _authState.value = AuthState.Error(
                    OtpCooldownPolicy.buildCooldownMessage(
                        remainingSeconds = active.remainingSeconds,
                        isLoginLimit = active.isLoginLimit
                    )
                )
                return@launch
            }
            startPhoneVerification(activity, session.phoneE164, token = resendToken)
        }
    }

    private fun startPhoneVerification(
        activity: Activity,
        phoneE164: String,
        token: PhoneAuthProvider.ForceResendingToken?
    ) {
        verificationJob?.cancel()
        _authState.value = AuthState.Loading

        verificationJob = viewModelScope.launch {
            var receivedEvent = false
            val stallGuard = launch {
                delay(45_000L)
                if (!receivedEvent && _authState.value is AuthState.Loading) {
                    _authState.value = AuthState.Error(
                        "Verification timed out. Please try again."
                    )
                    verificationJob?.cancel()
                }
            }
            try {
                authRepo.verifyPhoneNumber(activity, phoneE164, token)
                    .collect { event ->
                        receivedEvent = true
                        stallGuard.cancel()
                        when (event) {
                            is PhoneAuthEvent.CodeSent -> {
                                resendToken = event.resendToken
                                val cooldownSec = settingsManager.recordOtpSent(phoneE164)
                                _otpSession.value = OtpSession(
                                    phoneE164 = phoneE164,
                                    verificationId = event.verificationId,
                                    resendSecondsLeft = cooldownSec
                                )
                                _authState.value = AuthState.Idle
                                startResendCountdown(cooldownSec)
                            }

                            is PhoneAuthEvent.VerificationCompleted -> {
                                // Launch on an independent sibling coroutine so cancelling
                                // `verificationJob` never cancels the active sign-in!
                                launchSignIn(event.credential)
                            }

                            is PhoneAuthEvent.VerificationFailed -> {
                                Log.e("AuthViewModel", "Phone auth failed: ${event.message}")
                                val isRateLimited = event.message.contains("Too many", ignoreCase = true) ||
                                    event.message.contains("blocked", ignoreCase = true)
                                if (isRateLimited) {
                                    settingsManager.recordOtpServerThrottle(phoneE164)
                                    _authState.value = AuthState.Error(
                                        OtpCooldownPolicy.buildCooldownMessage(
                                            OtpCooldownPolicy.MAX_COOLDOWN_SECONDS.toLong()
                                        )
                                    )
                                } else {
                                    _authState.value = AuthState.Error(event.message)
                                }
                            }
                        }
                    }
            } finally {
                stallGuard.cancel()
            }
        }
    }

    private fun startResendCountdown(initialSeconds: Int = 60) {
        resendTimerJob?.cancel()
        resendTimerJob = viewModelScope.launch {
            var remaining = initialSeconds.coerceAtLeast(0)
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                _otpSession.value = _otpSession.value?.copy(resendSecondsLeft = remaining)
            }
        }
    }

    fun verifyOtp(otpCode: String) {
        val cleanOtp = otpCode.filter { it.isDigit() }
        if (cleanOtp.length != 6) {
            _authState.value = AuthState.Error("Please enter the 6-digit OTP")
            return
        }
        val session = _otpSession.value
        if (session == null) {
            _authState.value = AuthState.Error("OTP session expired. Please request a new code.")
            return
        }

        val credential = authRepo.buildPhoneCredential(session.verificationId, cleanOtp)
        launchSignIn(credential)
    }

    private fun launchSignIn(credential: PhoneAuthCredential) {
        if (signInJob?.isActive == true) return
        signInJob = viewModelScope.launch {
            signInWithPhoneCredential(credential)
        }
    }

    private suspend fun signInWithPhoneCredential(credential: PhoneAuthCredential) {
        _authState.value = AuthState.Loading
        try {
            val user = authRepo.signInWithCredential(credential)
            if (user != null) {
                verificationJob?.cancel()
                resendTimerJob?.cancel()
                FirestoreIdGenerator.userDocId(user.phoneNumber.orEmpty())?.let { phoneId ->
                    settingsManager.recordOtpLoginSuccess(phoneId)
                }
                handleAuthenticatedUser(user, fromInitialCheck = false)
            } else {
                _authState.value = AuthState.Error("Authentication failed. Please try again.")
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("AuthViewModel", "OTP sign-in failed", e)
            val msg = when {
                e.message?.contains("invalid", ignoreCase = true) == true ->
                    "Invalid OTP code. Please check and try again."
                e.message?.contains("expired", ignoreCase = true) == true ->
                    "OTP expired. Please request a new code."
                else -> e.localizedMessage ?: "Verification failed"
            }
            _authState.value = AuthState.Error(msg)
        }
    }

    private suspend fun handleAuthenticatedUser(user: FirebaseUser, fromInitialCheck: Boolean) {
        try {
            val phoneId = FirestoreIdGenerator.userDocId(user.phoneNumber ?: "")
            if (phoneId.isNullOrBlank()) {
                _authState.value = AuthState.Error("Verified phone number not found.")
                return
            }

            // Custom Document ID = canonical phone number (users/+91XXXXXXXXXX)
            val result = userRepo.getUserProfileSync(phoneId)
            val existingProfile = result.getOrNull()

            if (existingProfile != null) {
                if (existingProfile.isPlaceholder) {
                    // Pre-registered by Doctor: activate in-place right away (don't block on FCM token!)
                    val activationUpdates = mapOf<String, Any>(
                        "isPlaceholder" to false,
                        "authUid" to user.uid
                    )
                    val updateRes = userRepo.updateUserProfile(phoneId, activationUpdates)
                    if (updateRes.isFailure) {
                        _authState.value = AuthState.Error(
                            updateRes.exceptionOrNull()?.localizedMessage
                                ?: "Failed to activate profile."
                        )
                        return
                    }
                }

                // If non-placeholder user somehow has blank first name, ask for name
                if (!existingProfile.isPlaceholder && existingProfile.firstName.isBlank()) {
                    _otpSession.value = null
                    _authState.value = AuthState.NeedsInfo
                    syncDeviceMetadataInBackground(
                        phoneId = phoneId,
                        firebaseAuthUid = user.uid,
                        currentStoredAuthUid = existingProfile.authUid,
                        currentStoredFcmToken = existingProfile.fcmToken
                    )
                    return
                }

                // Navigate immediately; sync authUid & FCM token asynchronously so login feels instant
                settingsManager.setUserRole(existingProfile.role.name)
                settingsManager.setHasCompletedProfile(true)
                _otpSession.value = null
                _authState.value = AuthState.Success

                syncDeviceMetadataInBackground(
                    phoneId = phoneId,
                    firebaseAuthUid = user.uid,
                    currentStoredAuthUid = if (existingProfile.isPlaceholder) user.uid else existingProfile.authUid,
                    currentStoredFcmToken = existingProfile.fcmToken
                )
                return
            }

            // On cold start, if user previously completed profile and doc is now gone, admin deleted it
            if (fromInitialCheck) {
                val hasCompleted = settingsManager.hasCompletedProfileFlow.first()
                if (hasCompleted) {
                    signOut()
                    return
                }
            }

            // Brand-new self-registering user: ask for First Name & Last Name only
            _otpSession.value = null
            _authState.value = AuthState.NeedsInfo
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("AuthViewModel", "handleAuthenticatedUser failed", e)
            _authState.value = AuthState.Error(e.message ?: "Failed to read user data")
        }
    }

    fun completeProfile(firstName: String, lastName: String) {
        val cleanFirst = firstName.trim()
        val cleanLast = lastName.trim()
        if (cleanFirst.length < 2) {
            _authState.value = AuthState.Error("First name must be at least 2 characters")
            return
        }

        viewModelScope.launch {
            _authState.value = AuthState.Loading
            try {
                val currentUser = authRepo.getCurrentUserSync()
                if (currentUser == null) {
                    _authState.value = AuthState.Error("No authenticated user found.")
                    return@launch
                }

                val phoneId = FirestoreIdGenerator.userDocId(currentUser.phoneNumber ?: "")
                if (phoneId.isNullOrBlank()) {
                    _authState.value = AuthState.Error("Verified phone number not found.")
                    return@launch
                }

                // If doctor pre-registered this phone just now, activate in-place; else create at users/{phoneId}
                // Don't block registration on slow FCM token retrieval — sync it right after in background.
                val existing = userRepo.getUserProfileSync(phoneId).getOrNull()
                val saveResult = if (existing != null) {
                    val updates = mapOf<String, Any>(
                        "firstName" to cleanFirst,
                        "lastName" to cleanLast,
                        "isPlaceholder" to false,
                        "authUid" to currentUser.uid
                    )
                    userRepo.updateUserProfile(phoneId, updates)
                } else {
                    val newProfile = UserProfile(
                        uid = phoneId,
                        authUid = currentUser.uid,
                        firstName = cleanFirst,
                        lastName = cleanLast,
                        phoneNumber = phoneId,
                        role = UserRole.USER,
                        isPlaceholder = false,
                        fcmToken = ""
                    )
                    userRepo.createUserProfile(newProfile)
                }

                if (saveResult.isSuccess) {
                    settingsManager.setUserRole(existing?.role?.name ?: UserRole.USER.name)
                    settingsManager.setHasCompletedProfile(true)
                    _authState.value = AuthState.Success
                    syncDeviceMetadataInBackground(
                        phoneId = phoneId,
                        firebaseAuthUid = currentUser.uid,
                        currentStoredAuthUid = currentUser.uid,
                        currentStoredFcmToken = existing?.fcmToken.orEmpty()
                    )
                } else {
                    _authState.value = AuthState.Error(
                        saveResult.exceptionOrNull()?.localizedMessage ?: "Failed to save profile."
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e("MediSync", "completeProfile FAILED", e)
                _authState.value = AuthState.Error(e.message ?: "Failed to complete profile")
            }
        }
    }

    private fun syncDeviceMetadataInBackground(
        phoneId: String,
        firebaseAuthUid: String,
        currentStoredAuthUid: String,
        currentStoredFcmToken: String
    ) {
        viewModelScope.launch {
            try {
                val fcmToken = withTimeoutOrNull(5000L) { fetchFcmToken() }.orEmpty()
                val updates = mutableMapOf<String, Any>()
                if (firebaseAuthUid.isNotBlank() && currentStoredAuthUid != firebaseAuthUid) {
                    updates["authUid"] = firebaseAuthUid
                }
                if (fcmToken.isNotBlank() && currentStoredFcmToken != fcmToken) {
                    updates["fcmToken"] = fcmToken
                }
                if (updates.isNotEmpty()) {
                    userRepo.updateUserProfile(phoneId, updates)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.d("AuthViewModel", "Background device metadata sync skipped: ${e.localizedMessage}")
            }
        }
    }

    private suspend fun fetchFcmToken(): String {
        return try {
            FirebaseMessaging.getInstance().token.await()
        } catch (_: Exception) {
            ""
        }
    }
}
