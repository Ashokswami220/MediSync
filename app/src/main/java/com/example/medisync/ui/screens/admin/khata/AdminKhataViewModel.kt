package com.example.medisync.ui.screens.admin.khata

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medisync.model.KhataSummary
import com.example.medisync.model.UserProfile
import com.example.medisync.model.UserRole
import com.example.medisync.repo.AuthRepository
import com.example.medisync.repo.KhataRepository
import com.example.medisync.repo.UserRepository
import com.example.medisync.ui.components.sheets.SelectedPhoneContact
import com.example.medisync.utils.PhoneNumberUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.UUID

class AdminKhataViewModel(
    private val userRepository: UserRepository,
    private val khataRepository: KhataRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _allPatients = MutableStateFlow<List<UserProfile>>(emptyList())
    val allPatients: StateFlow<List<UserProfile>> = _allPatients.asStateFlow()

    private val _totalPendingDue = MutableStateFlow(0.0)
    val totalPendingDue: StateFlow<Double> = _totalPendingDue.asStateFlow()

    private val _totalCollected = MutableStateFlow(0.0)
    val totalCollected: StateFlow<Double> = _totalCollected.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isCreatingCustomer = MutableStateFlow(false)
    val isCreatingCustomer: StateFlow<Boolean> = _isCreatingCustomer.asStateFlow()

    init {
        observeCustomers()
    }

    private fun observeCustomers() {
        viewModelScope.launch {
            val currentAdminUid = authRepository.getCurrentUserUid()
            userRepository.getAllUsers()
                .catch {
                    _isLoading.value = false
                }
                .collect { profiles ->
                    val claimedPlaceholderUids = profiles
                        .flatMap { it.previousUids }
                        .toSet()

                    val validPatients = profiles
                        .filter { it.uid != currentAdminUid }
                        .filter { it.role != UserRole.ADMIN }
                        .filter { it.uid !in claimedPlaceholderUids }
                        .sortedByDescending {
                            maxOf(it.khata.lastTransactionAt, it.accountCreatedTime)
                        }

                    _allPatients.value = validPatients
                    _totalPendingDue.value = validPatients
                        .filter { it.khata.currentBalance > 0.0 }
                        .sumOf { it.khata.currentBalance }
                    _totalCollected.value = validPatients
                        .sumOf { it.khata.totalCredit }
                    _isLoading.value = false
                }
        }
    }

    /**
     * Adds a single customer to Khata using the unified users collection.
     */
    fun addOrOpenCustomerForKhata(
        firstName: String,
        lastName: String,
        phoneNumber: String,
        onResult: (userUid: String?, message: String) -> Unit
    ) {
        viewModelScope.launch {
            _isCreatingCustomer.value = true
            try {
                val normalizedPhone = PhoneNumberUtils.normalizeToE164(phoneNumber)
                if (normalizedPhone == null) {
                    _isCreatingCustomer.value = false
                    onResult(null, "Please enter a valid 10-digit phone number")
                    return@launch
                }

                val existing = userRepository.findUserByPhone(normalizedPhone)
                if (existing != null) {
                    khataRepository.activateKhataForUser(existing.uid)
                    _isCreatingCustomer.value = false
                    onResult(existing.uid, "Opened existing customer's Khata")
                    return@launch
                }

                val newUid = UUID.randomUUID().toString()
                val newProfile = UserProfile(
                    uid = newUid,
                    firstName = firstName.trim(),
                    lastName = lastName.trim(),
                    phoneNumber = normalizedPhone,
                    role = UserRole.USER,
                    isPlaceholder = true,
                    khata = KhataSummary(hasKhataActivity = true)
                )

                val result = userRepository.createUserProfile(newProfile)
                _isCreatingCustomer.value = false
                if (result.isSuccess) {
                    onResult(newUid, "Customer added to Khata")
                } else {
                    onResult(
                        null,
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to add customer"
                    )
                }
            } catch (e: Exception) {
                _isCreatingCustomer.value = false
                onResult(null, e.localizedMessage ?: "An error occurred")
            }
        }
    }

    /**
     * Batch-adds multiple phone contacts into Khata & unified users collection.
     * Existing MediSync users are activated in Khata without duplicating; new contacts
     * are pre-registered with khata.hasKhataActivity = true.
     */
    fun addMultipleContactsForKhata(
        contacts: List<SelectedPhoneContact>,
        onResult: (Boolean, String) -> Unit
    ) {
        if (contacts.isEmpty()) return
        viewModelScope.launch {
            _isCreatingCustomer.value = true
            try {
                val existingByPhone = _allPatients.value.mapNotNull { profile ->
                    val norm = PhoneNumberUtils.normalizeToE164(profile.phoneNumber)
                    if (norm != null) norm to profile else null
                }.toMap()

                val toCreate = mutableListOf<UserProfile>()
                val toActivateUids = mutableListOf<String>()

                for (contact in contacts.distinctBy { it.phoneE164 }) {
                    val existing = existingByPhone[contact.phoneE164]
                        ?: userRepository.findUserByPhone(contact.phoneE164)
                    if (existing != null) {
                        if (!existing.khata.hasKhataActivity) {
                            toActivateUids.add(existing.uid)
                        }
                    } else {
                        toCreate.add(
                            UserProfile(
                                uid = UUID.randomUUID().toString(),
                                firstName = contact.firstName.trim(),
                                lastName = contact.lastName.trim(),
                                phoneNumber = contact.phoneE164,
                                role = UserRole.USER,
                                isPlaceholder = true,
                                khata = KhataSummary(hasKhataActivity = true)
                            )
                        )
                    }
                }

                if (toCreate.isNotEmpty()) {
                    val createRes = userRepository.createUserProfilesBatch(toCreate)
                    if (createRes.isFailure) {
                        _isCreatingCustomer.value = false
                        onResult(
                            false,
                            createRes.exceptionOrNull()?.localizedMessage ?: "Failed to add contacts"
                        )
                        return@launch
                    }
                }

                if (toActivateUids.isNotEmpty()) {
                    val actRes = khataRepository.activateKhataForUsers(toActivateUids)
                    if (actRes.isFailure) {
                        _isCreatingCustomer.value = false
                        onResult(
                            false,
                            actRes.exceptionOrNull()?.localizedMessage ?: "Failed to activate Khata"
                        )
                        return@launch
                    }
                }

                val totalAdded = toCreate.size + toActivateUids.size
                _isCreatingCustomer.value = false
                if (totalAdded > 0) {
                    onResult(
                        true,
                        "Added $totalAdded customer${if (totalAdded > 1) "s" else ""} to Khata"
                    )
                } else {
                    onResult(false, "Selected contacts are already in Khata")
                }
            } catch (e: Exception) {
                _isCreatingCustomer.value = false
                onResult(false, e.localizedMessage ?: "Failed to add contacts")
            }
        }
    }

    /**
     * Batch-activates Khata for multiple existing MediSync patients in one Firestore batch.
     */
    fun activateExistingPatients(
        patients: List<UserProfile>,
        onResult: (Boolean, String) -> Unit
    ) {
        if (patients.isEmpty()) return
        viewModelScope.launch {
            _isCreatingCustomer.value = true
            val result = khataRepository.activateKhataForUsers(patients.map { it.uid })
            _isCreatingCustomer.value = false
            if (result.isSuccess) {
                val count = patients.size
                onResult(true, "Added $count patient${if (count > 1) "s" else ""} to Khata")
            } else {
                onResult(
                    false,
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to add patients"
                )
            }
        }
    }
}
