package com.example.medisync.ui.screens.admin.khata

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medisync.model.KhataEntry
import com.example.medisync.model.KhataEntryType
import com.example.medisync.model.UserProfile
import com.example.medisync.repo.KhataRepository
import com.example.medisync.repo.UserRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class KhataDetailViewModel(
    private val userRepository: UserRepository,
    private val khataRepository: KhataRepository
) : ViewModel() {

    private val _customer = MutableStateFlow<UserProfile?>(null)
    val customer: StateFlow<UserProfile?> = _customer.asStateFlow()

    private val _entries = MutableStateFlow<List<KhataEntry>>(emptyList())
    val entries: StateFlow<List<KhataEntry>> = _entries.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private var loadJob: Job? = null
    private var activeUserUid: String = ""

    fun loadCustomer(userUid: String) {
        if (userUid.isBlank()) return
        activeUserUid = userUid
        loadJob?.cancel()
        _isLoading.value = true

        loadJob = viewModelScope.launch {
            userRepository.getUserProfile(userUid)
                .catch {
                    _isLoading.value = false
                }
                .flatMapLatest { profile ->
                    _customer.value = profile
                    if (profile != null) {
                        khataRepository.getEntriesForUser(profile.uid, profile.previousUids)
                    } else {
                        flowOf(emptyList())
                    }
                }
                .catch {
                    _isLoading.value = false
                }
                .collect { entryList ->
                    _entries.value = entryList
                    _isLoading.value = false
                }
        }
    }

    fun addEntry(
        type: KhataEntryType,
        amount: Double,
        note: String,
        paymentMode: String,
        onResult: (success: Boolean, message: String, entry: KhataEntry?) -> Unit
    ) {
        val uid = _customer.value?.uid ?: activeUserUid
        if (uid.isBlank()) {
            onResult(false, "Customer not loaded", null)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val result = khataRepository.addEntry(
                userUid = uid,
                type = type,
                amount = amount,
                note = note,
                paymentMode = paymentMode
            )
            _isSaving.value = false
            result.onSuccess { entry ->
                onResult(true, "Entry saved", entry)
            }.onFailure { err ->
                onResult(false, err.localizedMessage ?: "Failed to save entry", null)
            }
        }
    }

    fun deleteEntry(
        entry: KhataEntry,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val activeUid = _customer.value?.uid ?: activeUserUid
        if (activeUid.isBlank()) return
        viewModelScope.launch {
            val result = khataRepository.deleteEntry(
                activeUserUid = activeUid,
                entryOwnerUid = entry.ownerUid.ifBlank { activeUid },
                entryId = entry.id
            )
            result.onSuccess {
                onResult(true, "Entry deleted")
            }.onFailure { err ->
                onResult(false, err.localizedMessage ?: "Failed to delete entry")
            }
        }
    }
}
