package com.example.medisync.model

import com.example.medisync.utils.FirestoreIdGenerator

data class ContactModel(
    val id: String = FirestoreIdGenerator.contactId("contact", "item"),
    val name: String = "",
    val role: String = "Doctor",
    val experience: String = "",
    val phone: String = "",
    val imageResName: String = "holding_flowers", // "doctor1", "doctor2", "holding_flowers"
    val headingItem: Boolean = false,
    val category: String = "Doctor"
)

data class AppConfig(
    val contacts: List<ContactModel> = emptyList()
)
