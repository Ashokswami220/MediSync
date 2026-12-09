package com.example.medisync.repo

import com.example.medisync.model.DeletionRequest
import kotlinx.coroutines.flow.Flow

interface DeletionRequestRepository {
    suspend fun submitRequest(request: DeletionRequest): Result<DeletionRequest>
    fun getRequestsForUser(userUid: String): Flow<List<DeletionRequest>>
    suspend fun cancelRequest(requestId: String): Result<Unit>
    fun getAllRequests(): Flow<List<DeletionRequest>>
    suspend fun approveDataDeletion(request: DeletionRequest, adminPhone: String, adminNote: String = ""): Result<Unit>
    suspend fun approveAccountDeletion(request: DeletionRequest, adminPhone: String, adminNote: String = ""): Result<Unit>
    suspend fun rejectRequest(requestId: String, adminPhone: String, adminNote: String = ""): Result<Unit>
}
