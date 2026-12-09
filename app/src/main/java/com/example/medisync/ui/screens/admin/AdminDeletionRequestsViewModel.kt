package com.example.medisync.ui.screens.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medisync.model.DeletionRequest
import com.example.medisync.model.DeletionRequestType
import com.example.medisync.repo.AuthRepository
import com.example.medisync.repo.DeletionRequestRepository
import com.example.medisync.repo.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class DeletionRequestUiItem(
    val request: DeletionRequest,
    val pendingKhataBalance: Double = 0.0
)

class AdminDeletionRequestsViewModel(
    private val deletionRequestRepo: DeletionRequestRepository,
    private val userRepository: UserRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _items = MutableStateFlow<List<DeletionRequestUiItem>>(emptyList())
    val items: StateFlow<List<DeletionRequestUiItem>> = _items.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _processingId = MutableStateFlow<String?>(null)
    val processingId: StateFlow<String?> = _processingId.asStateFlow()

    init {
        observeRequests()
    }

    private fun observeRequests() {
        viewModelScope.launch {
            combine(
                deletionRequestRepo.getAllRequests(),
                userRepository.getAllUsers()
            ) { requests, users ->
                val balanceByUid = users.associate { it.uid to it.khata.currentBalance }
                requests.map { req ->
                    DeletionRequestUiItem(
                        request = req,
                        pendingKhataBalance = balanceByUid[req.userUid] ?: 0.0
                    )
                }
            }.collect { combined ->
                _items.value = combined
                _isLoading.value = false
            }
        }
    }

    fun approveRequest(
        request: DeletionRequest,
        adminNote: String,
        onResult: (Boolean, String) -> Unit
    ) {
        if (_processingId.value != null) return
        viewModelScope.launch {
            _processingId.value = request.id
            val adminPhone = authRepository.getCurrentUserUid().orEmpty()
            val result = when (request.resolvedType()) {
                DeletionRequestType.ACCOUNT ->
                    deletionRequestRepo.approveAccountDeletion(request, adminPhone, adminNote)
                DeletionRequestType.DATA ->
                    deletionRequestRepo.approveDataDeletion(request, adminPhone, adminNote)
            }
            _processingId.value = null
            if (result.isSuccess) {
                val msg = if (request.resolvedType() == DeletionRequestType.ACCOUNT) {
                    "Account & data deleted"
                } else {
                    "User data cleared"
                }
                onResult(true, msg)
            } else {
                onResult(
                    false,
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to process deletion"
                )
            }
        }
    }

    fun rejectRequest(
        requestId: String,
        adminNote: String,
        onResult: (Boolean, String) -> Unit
    ) {
        if (_processingId.value != null) return
        viewModelScope.launch {
            _processingId.value = requestId
            val adminPhone = authRepository.getCurrentUserUid().orEmpty()
            val result = deletionRequestRepo.rejectRequest(requestId, adminPhone, adminNote)
            _processingId.value = null
            if (result.isSuccess) {
                onResult(true, "Request rejected")
            } else {
                onResult(
                    false,
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to reject request"
                )
            }
        }
    }
}
