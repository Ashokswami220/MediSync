package com.example.medisync.ui.screens.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medisync.data.SettingsManager
import com.example.medisync.model.DeletionRequest
import com.example.medisync.model.DeletionRequestStatus
import com.example.medisync.model.UserProfile
import com.example.medisync.repo.AuthRepository
import com.example.medisync.repo.DeletionRequestRepository
import com.example.medisync.repo.UserRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed class ProfileState {
    object Loading : ProfileState()
    data class Success(val profile: UserProfile) : ProfileState()
    data class Error(val message: String) : ProfileState()
    object Deleted : ProfileState()
}

sealed class ProfileUpdateState {
    object Idle : ProfileUpdateState()
    object Saving : ProfileUpdateState()
    object Success : ProfileUpdateState()
    data class Error(val message: String) : ProfileUpdateState()
}

class ProfileViewModel(
    private val authRepo: AuthRepository,
    private val userRepo: UserRepository,
    private val deletionRequestRepo: DeletionRequestRepository,
    private val settingsManager: SettingsManager
) : ViewModel() {

    private val _profileState = MutableStateFlow<ProfileState>(ProfileState.Loading)
    val profileState: StateFlow<ProfileState> = _profileState.asStateFlow()

    private val _updateState = MutableStateFlow<ProfileUpdateState>(ProfileUpdateState.Idle)
    val updateState: StateFlow<ProfileUpdateState> = _updateState.asStateFlow()

    private val _userDeletionRequests = MutableStateFlow<List<DeletionRequest>>(emptyList())
    val userDeletionRequests: StateFlow<List<DeletionRequest>> = _userDeletionRequests.asStateFlow()

    init {
        loadProfile()
    }

    private var profileJob: Job? = null
    private var deletionRequestsJob: Job? = null
    private var hasLoadedProfileOnce = false

    fun loadProfile() {
        if (_profileState.value !is ProfileState.Success) {
            _profileState.value = ProfileState.Loading
        }
        profileJob?.cancel()
        deletionRequestsJob?.cancel()

        val userDocId = authRepo.getCurrentUserUid()
        if (userDocId.isNullOrBlank()) {
            hasLoadedProfileOnce = false
            _userDeletionRequests.value = emptyList()
            _profileState.value = ProfileState.Error("User not logged in.")
            return
        }

        profileJob = viewModelScope.launch {
            try {
                userRepo.getUserProfile(userDocId)
                    .collect { profile ->
                        if (profile != null) {
                            hasLoadedProfileOnce = true
                            _profileState.value = ProfileState.Success(profile)
                        } else {
                            // Only treat missing doc as admin-deleted if profile previously existed!
                            // Brand-new users in AuthState.NeedsInfo have no Firestore doc yet.
                            val hadCompletedBefore = settingsManager.hasCompletedProfileFlow.first()
                            if (hasLoadedProfileOnce || hadCompletedBefore) {
                                _profileState.value = ProfileState.Deleted
                            } else {
                                _profileState.value = ProfileState.Loading
                            }
                        }
                    }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _profileState.value = ProfileState.Error(e.message ?: "Failed to load profile")
            }
        }

        deletionRequestsJob = viewModelScope.launch {
            try {
                deletionRequestRepo.getRequestsForUser(userDocId).collect { requests ->
                    _userDeletionRequests.value = requests
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    fun updateProfile(firstName: String, lastName: String, phoneNumber: String) {
        viewModelScope.launch {
            _updateState.value = ProfileUpdateState.Saving
            try {
                val userDocId = authRepo.getCurrentUserUid()
                if (!userDocId.isNullOrBlank()) {
                    val updates = mapOf(
                        "firstName" to firstName,
                        "lastName" to lastName
                    )
                    val result = userRepo.updateUserProfile(userDocId, updates)
                    if (result.isSuccess) {
                        _updateState.value = ProfileUpdateState.Success
                        loadProfile()
                    } else {
                        _updateState.value = ProfileUpdateState.Error("Failed to update profile.")
                    }
                } else {
                    _updateState.value = ProfileUpdateState.Error("User not logged in.")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _updateState.value =
                    ProfileUpdateState.Error(e.message ?: "Failed to update profile")
            }
        }
    }

    fun resetUpdateState() {
        _updateState.value = ProfileUpdateState.Idle
    }

    fun submitDeletionRequest(
        mode: DeleteActionMode,
        reason: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val userDocId = authRepo.getCurrentUserUid()
                if (userDocId.isNullOrBlank()) {
                    onResult(false, "Please log in to submit a deletion request.")
                    return@launch
                }

                val hasDuplicate = _userDeletionRequests.value.any {
                    it.resolvedStatus() == DeletionRequestStatus.PENDING &&
                        it.type == mode.name
                }
                if (hasDuplicate) {
                    onResult(false, "You already have a pending request of this type.")
                    return@launch
                }

                val profile = (_profileState.value as? ProfileState.Success)?.profile
                val userName = profile?.let { "${it.firstName} ${it.lastName}".trim() }
                    ?.ifBlank { "Patient" }
                    ?: "Patient"

                val request = DeletionRequest(
                    userUid = userDocId,
                    authUid = authRepo.getCurrentFirebaseAuthUid().orEmpty(),
                    userName = userName,
                    userPhone = userDocId,
                    type = mode.name,
                    reason = reason.trim()
                )

                val res = deletionRequestRepo.submitRequest(request)
                if (res.isSuccess) {
                    onResult(true, "Deletion request submitted for admin review")
                } else {
                    onResult(
                        false,
                        res.exceptionOrNull()?.localizedMessage ?: "Failed to submit request"
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onResult(false, e.message ?: "Failed to submit request")
            }
        }
    }

    fun cancelDeletionRequest(
        requestId: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val res = deletionRequestRepo.cancelRequest(requestId)
            if (res.isSuccess) {
                onResult(true, "Deletion request cancelled")
            } else {
                onResult(
                    false,
                    res.exceptionOrNull()?.localizedMessage ?: "Failed to cancel request"
                )
            }
        }
    }
}
