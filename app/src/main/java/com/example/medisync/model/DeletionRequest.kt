package com.example.medisync.model

import com.google.firebase.firestore.Exclude

enum class DeletionRequestType {
    DATA,
    ACCOUNT
}

enum class DeletionRequestStatus {
    PENDING,
    APPROVED,
    REJECTED
}

data class DeletionRequest(
    val id: String = "",
    val userUid: String = "",
    val authUid: String = "",
    val userName: String = "",
    val userPhone: String = "",
    val type: String = DeletionRequestType.DATA.name,
    val status: String = DeletionRequestStatus.PENDING.name,
    val reason: String = "",
    val requestedAt: Long = System.currentTimeMillis(),
    val reviewedAt: Long = 0L,
    val reviewedByPhone: String = "",
    val adminNote: String = ""
) {
    @Exclude
    fun resolvedType(): DeletionRequestType =
        runCatching { DeletionRequestType.valueOf(type) }.getOrDefault(DeletionRequestType.DATA)

    @Exclude
    fun resolvedStatus(): DeletionRequestStatus =
        runCatching { DeletionRequestStatus.valueOf(status) }.getOrDefault(DeletionRequestStatus.PENDING)
}
