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
import com.example.medisync.utils.PhoneNumberUtils
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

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
                _authState.value = AuthState.Error(e.message ?: "Failed to check auth state")
            }
        }
    }

    fun resetState() {
        _authState.value = AuthState.Idle
    }

    fun changePhoneNumber() {
        verificationJob?.cancel()
        resendTimerJob?.cancel()
        resendToken = null
        _otpSession.value = null
        _authState.value = AuthState.Idle
    }

    fun signOut() {
        verificationJob?.cancel()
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
        resendToken = null
        startPhoneVerification(activity, e164, token = null)
    }

    fun resendOtp(activity: Activity) {
        val session = _otpSession.value ?: return
        if (session.resendSecondsLeft > 0) return
        startPhoneVerification(activity, session.phoneE164, token = resendToken)
    }

    private fun startPhoneVerification(
        activity: Activity,
        phoneE164: String,
        token: PhoneAuthProvider.ForceResendingToken?
    ) {
        verificationJob?.cancel()
        _authState.value = AuthState.Loading

        verificationJob = viewModelScope.launch {
            authRepo.verifyPhoneNumber(activity, phoneE164, token)
                .collect { event ->
                    when (event) {
                        is PhoneAuthEvent.CodeSent -> {
                            resendToken = event.resendToken
                            _otpSession.value = OtpSession(
                                phoneE164 = phoneE164,
                                verificationId = event.verificationId,
                                resendSecondsLeft = 60
                            )
                            _authState.value = AuthState.Idle
                            startResendCountdown()
                        }

                        is PhoneAuthEvent.VerificationCompleted -> {
                            signInWithPhoneCredential(event.credential)
                        }

                        is PhoneAuthEvent.VerificationFailed -> {
                            Log.e("AuthViewModel", "Phone auth failed: ${event.message}")
                            _authState.value = AuthState.Error(event.message)
                        }
                    }
                }
        }
    }

    private fun startResendCountdown() {
        resendTimerJob?.cancel()
        resendTimerJob = viewModelScope.launch {
            var remaining = 60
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
        viewModelScope.launch {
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
                handleAuthenticatedUser(user, fromInitialCheck = false)
            } else {
                _authState.value = AuthState.Error("Authentication failed. Please try again.")
            }
        } catch (e: Exception) {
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
            val verifiedPhone = PhoneNumberUtils.normalizeToE164(user.phoneNumber ?: "")
                ?: user.phoneNumber.orEmpty()

            val result = userRepo.getUserProfileSync(user.uid)
            val existingProfile = result.getOrNull()

            if (existingProfile != null) {
                if (existingProfile.firstName.isBlank()) {
                    _otpSession.value = null
                    _authState.value = AuthState.NeedsInfo
                    return
                }

                val updates = mutableMapOf<String, Any>()
                if (verifiedPhone.isNotBlank() && existingProfile.phoneNumber != verifiedPhone) {
                    updates["phoneNumber"] = verifiedPhone
                }
                val fcmToken = fetchFcmToken()
                if (fcmToken.isNotBlank() && existingProfile.fcmToken != fcmToken) {
                    updates["fcmToken"] = fcmToken
                }
                if (updates.isNotEmpty()) {
                    userRepo.updateUserProfile(user.uid, updates)
                }

                settingsManager.setUserRole(existingProfile.role.name)
                settingsManager.setHasCompletedProfile(true)
                _otpSession.value = null
                _authState.value = AuthState.Success
                return
            }

            // No profile at user.uid yet. Check for pre-registered placeholder by verified phone.
            val placeholder = if (verifiedPhone.isNotBlank()) {
                userRepo.findPlaceholder(verifiedPhone)
            } else {
                null
            }

            if (placeholder != null) {
                // Zero-prompt silent auto-claim: carry over name, members, memberVitals, vitals, khata & reports!
                Log.d("MediSync", "Auto-claiming placeholder ${placeholder.uid} for ${user.uid}")
                val fullName = "${placeholder.firstName} ${placeholder.lastName}".trim()
                    .ifBlank { "User" }
                val fcmToken = fetchFcmToken()

                val claimedProfile = UserProfile(
                    uid = user.uid,
                    firstName = placeholder.firstName.ifBlank { "User" },
                    lastName = placeholder.lastName,
                    phoneNumber = verifiedPhone.ifBlank { placeholder.phoneNumber },
                    role = UserRole.USER,
                    bloodType = placeholder.bloodType,
                    bloodPressure = placeholder.bloodPressure,
                    bloodSugar = placeholder.bloodSugar,
                    bloodTypeLastUpdated = placeholder.bloodTypeLastUpdated,
                    bloodPressureLastUpdated = placeholder.bloodPressureLastUpdated,
                    bloodSugarLastUpdated = placeholder.bloodSugarLastUpdated,
                    members = placeholder.members,
                    memberVitals = placeholder.memberVitals,
                    documents = placeholder.documents,
                    khata = placeholder.khata,
                    reports = placeholder.reports,
                    previousUids = listOf(placeholder.uid),
                    fcmToken = fcmToken
                )

                // 1. Create real profile FIRST while placeholder still exists (so Firestore rules verify khata)
                val createResult = userRepo.createUserProfile(claimedProfile)
                if (createResult.isFailure) {
                    _authState.value = AuthState.Error(
                        createResult.exceptionOrNull()?.localizedMessage
                            ?: "Failed to activate your pre-registered profile."
                    )
                    return
                }

                // 2. Re-link documents & clean up placeholder doc
                userRepo.claimPlaceholder(
                    placeholderUid = placeholder.uid,
                    realUserUid = user.uid,
                    realUserName = fullName,
                    verifiedPhoneE164 = verifiedPhone
                )

                settingsManager.setUserRole(UserRole.USER.name)
                settingsManager.setHasCompletedProfile(true)
                _otpSession.value = null
                _authState.value = AuthState.Success
                return
            }

            // If checking on cold start and user had completed profile previously, admin deleted their account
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

                val verifiedPhone = PhoneNumberUtils.normalizeToE164(currentUser.phoneNumber ?: "")
                    ?: currentUser.phoneNumber.orEmpty()
                val fcmToken = fetchFcmToken()

                // Double-check placeholder just in case one was added right before saving
                val placeholder = if (verifiedPhone.isNotBlank()) {
                    userRepo.findPlaceholder(verifiedPhone)
                } else null

                val newProfile = if (placeholder != null) {
                    UserProfile(
                        uid = currentUser.uid,
                        firstName = cleanFirst,
                        lastName = cleanLast,
                        phoneNumber = verifiedPhone,
                        role = UserRole.USER,
                        bloodType = placeholder.bloodType,
                        bloodPressure = placeholder.bloodPressure,
                        bloodSugar = placeholder.bloodSugar,
                        bloodTypeLastUpdated = placeholder.bloodTypeLastUpdated,
                        bloodPressureLastUpdated = placeholder.bloodPressureLastUpdated,
                        bloodSugarLastUpdated = placeholder.bloodSugarLastUpdated,
                        members = placeholder.members,
                        memberVitals = placeholder.memberVitals,
                        documents = placeholder.documents,
                        khata = placeholder.khata,
                        reports = placeholder.reports,
                        previousUids = listOf(placeholder.uid),
                        fcmToken = fcmToken
                    )
                } else {
                    UserProfile(
                        uid = currentUser.uid,
                        firstName = cleanFirst,
                        lastName = cleanLast,
                        phoneNumber = verifiedPhone,
                        role = UserRole.USER,
                        fcmToken = fcmToken
                    )
                }

                val result = userRepo.createUserProfile(newProfile)
                if (result.isSuccess) {
                    if (placeholder != null) {
                        userRepo.claimPlaceholder(
                            placeholderUid = placeholder.uid,
                            realUserUid = currentUser.uid,
                            realUserName = "$cleanFirst $cleanLast".trim(),
                            verifiedPhoneE164 = verifiedPhone
                        )
                    }
                    settingsManager.setUserRole(UserRole.USER.name)
                    settingsManager.setHasCompletedProfile(true)
                    _authState.value = AuthState.Success
                } else {
                    _authState.value = AuthState.Error(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to save profile."
                    )
                }
            } catch (e: Exception) {
                Log.e("MediSync", "completeProfile FAILED", e)
                _authState.value = AuthState.Error(e.message ?: "Failed to complete profile")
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
