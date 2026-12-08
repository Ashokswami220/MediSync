package com.example.medisync.ui.screens.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medisync.model.UserRole
import com.example.medisync.repo.AuthRepository
import com.example.medisync.repo.DocumentRepository
import com.example.medisync.repo.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UserAdminModel(
    val uid: String,
    val name: String,
    val lastReportName: String,
    val lastReportTime: String,
    val hasViewed: Boolean,
    val timestamp: Long = 0L,
    val avatarUrl: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val isPreRegistered: Boolean = false
)

class UserListViewModel(
    private val userRepository: UserRepository,
    private val documentRepository: DocumentRepository,
    private val authRepo: AuthRepository
) : ViewModel() {

    private val _usersState = MutableStateFlow<List<UserAdminModel>>(emptyList())
    val usersState: StateFlow<List<UserAdminModel>> = _usersState.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var isFetchingStarted = false

    fun fetchUsers() {
        if (isFetchingStarted) return
        isFetchingStarted = true
        _isLoading.value = true
        viewModelScope.launch {
            val usersFlow = userRepository.getAllUsers()
                .catch { _ ->
                    _isLoading.value = false
                }

            combine(usersFlow, documentRepository.getDocuments(null)) { profiles, docs ->
                // Sort docs by newest
                val sortedDocs = docs.sortedByDescending { it.uploadedAt }

                // Map profiles
                val currentUserId = authRepo.getCurrentUserUid()

                // Collect all UIDs that are claimed via previousUids
                val claimedPlaceholderUids = profiles
                    .flatMap { it.previousUids }
                    .toSet()

                val adminModels = profiles
                    .filter { it.uid != currentUserId }
                    .filter { it.role != UserRole.ADMIN }
                    .filter { it.uid !in claimedPlaceholderUids }
                    .map { profile ->
                        val allUids = listOf(profile.uid) + profile.previousUids
                        val userDocs = sortedDocs.filter { it.linkedUserUid in allUids }
                        val latestDoc = userDocs.firstOrNull()

                        val fullName = "${profile.firstName} ${profile.lastName}".trim()

                        UserAdminModel(
                            uid = profile.uid,
                            name = fullName.ifEmpty { "Unknown User" },
                            lastReportName = latestDoc?.documentName ?: "No Reports Yet",
                            lastReportTime = if (latestDoc != null) {
                                val formatter =
                                    SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                                formatter.format(Date(latestDoc.uploadedAt))
                            } else "",
                            hasViewed = false, // Default to false
                            timestamp = latestDoc?.uploadedAt ?: profile.accountCreatedTime,
                            avatarUrl = profile.avatarUrl,
                            phoneNumber = profile.phoneNumber,
                            email = profile.email,
                            isPreRegistered = profile.isPlaceholder
                        )
                    }

                // Sort by default: Newest first based on latest report
                adminModels.sortedByDescending { it.timestamp }
            }.catch { _ ->
                _isLoading.value = false
                _usersState.value = emptyList()
            }
                .collect { adminModels ->
                    _usersState.value = adminModels
                    _isLoading.value = false
                }
        }
    }


    fun deleteSelectedUsers(uids: List<String>, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            // Also clear data when deleting users
            documentRepository.clearDataForUsers(uids)
            val result = userRepository.deleteUsers(uids)
            _isLoading.value = false
            if (result.isSuccess) {
                onResult(true, "Successfully deleted users")
            } else {
                onResult(false, result.exceptionOrNull()?.message ?: "Failed to delete users")
            }
        }
    }

    fun clearDataForSelectedUsers(uids: List<String>, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val result = documentRepository.clearDataForUsers(uids)
            _isLoading.value = false
            if (result.isSuccess) {
                val updates = mapOf(
                    "members" to emptyList<String>(),
                    "bloodType" to "",
                    "bloodPressure" to "",
                    "bloodSugar" to "",
                    "documents" to emptyList<String>()
                )
                uids.forEach { uid ->
                    userRepository.updateUserProfile(uid, updates)
                }
                onResult(true, "Successfully cleared data")
            } else {
                onResult(false, result.exceptionOrNull()?.message ?: "Failed to clear data")
            }
        }
    }

    fun createPlaceholderUser(
        firstName: String,
        lastName: String,
        phoneNumber: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val normalizedPhone = com.example.medisync.utils.PhoneNumberUtils.normalizeToE164(phoneNumber)
                if (normalizedPhone == null) {
                    onResult(false, "Please enter a valid 10-digit phone number")
                    return@launch
                }

                // Check if user already exists
                val exists = userRepository.checkUserExists(normalizedPhone)
                if (exists) {
                    onResult(false, "A user with this phone number already exists")
                    return@launch
                }

                val placeholderUid = java.util.UUID.randomUUID()
                    .toString()
                val profile = com.example.medisync.model.UserProfile(
                    uid = placeholderUid,
                    firstName = firstName,
                    lastName = lastName,
                    phoneNumber = normalizedPhone,
                    role = UserRole.USER,
                    isPlaceholder = true
                )

                val result = userRepository.createUserProfile(profile)
                if (result.isSuccess) {
                    onResult(true, "Pre-registered user created")
                } else {
                    onResult(false, result.exceptionOrNull()?.message ?: "Failed to create user")
                }
            } catch (e: Exception) {
                onResult(false, e.message ?: "An error occurred")
            }
        }
    }

    fun createPlaceholderUsersBatch(
        contacts: List<com.example.medisync.ui.components.sheets.SelectedPhoneContact>,
        onResult: (Boolean, String) -> Unit
    ) {
        if (contacts.isEmpty()) return
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val existingPhones = _usersState.value
                    .mapNotNull { com.example.medisync.utils.PhoneNumberUtils.normalizeToE164(it.phoneNumber) }
                    .toSet()

                val toCreate = mutableListOf<com.example.medisync.model.UserProfile>()
                var skippedCount = 0

                for (contact in contacts.distinctBy { it.phoneE164 }) {
                    val alreadyInMemory = contact.phoneE164 in existingPhones
                    val alreadyInDb = if (alreadyInMemory) true else userRepository.checkUserExists(contact.phoneE164)
                    if (alreadyInDb) {
                        skippedCount++
                    } else {
                        toCreate.add(
                            com.example.medisync.model.UserProfile(
                                uid = java.util.UUID.randomUUID().toString(),
                                firstName = contact.firstName.trim(),
                                lastName = contact.lastName.trim(),
                                phoneNumber = contact.phoneE164,
                                role = UserRole.USER,
                                isPlaceholder = true
                            )
                        )
                    }
                }

                if (toCreate.isEmpty()) {
                    _isLoading.value = false
                    onResult(false, "All selected contacts already exist")
                    return@launch
                }

                val result = userRepository.createUserProfilesBatch(toCreate)
                _isLoading.value = false
                if (result.isSuccess) {
                    val msg = if (skippedCount > 0) {
                        "Added ${toCreate.size} users ($skippedCount already existed)"
                    } else {
                        "Added ${toCreate.size} pre-registered user${if (toCreate.size > 1) "s" else ""}"
                    }
                    onResult(true, msg)
                } else {
                    onResult(false, result.exceptionOrNull()?.message ?: "Failed to add users")
                }
            } catch (e: Exception) {
                _isLoading.value = false
                onResult(false, e.message ?: "An error occurred")
            }
        }
    }
}
