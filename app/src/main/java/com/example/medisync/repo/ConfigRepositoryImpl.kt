package com.example.medisync.repo

import com.example.medisync.model.AppConfig
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class ConfigRepositoryImpl(
    firestore: FirebaseFirestore
) : ConfigRepository {

    private val configRef = firestore.collection("config")
        .document("appConfig")

    override fun getConfig(): Flow<AppConfig> = callbackFlow {
        val listener = configRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(AppConfig())
                return@addSnapshotListener
            }

            if (snapshot != null && snapshot.exists()) {
                val config = snapshot.toObject(AppConfig::class.java)
                if (config != null) {
                    trySend(config)
                } else {
                    trySend(AppConfig())
                }
            } else {
                trySend(AppConfig())
            }
        }
        awaitClose { listener.remove() }
    }

    override suspend fun updateConfig(config: AppConfig): Result<Unit> = runCatching {
        configRef.set(config)
            .await()
    }

    override suspend fun updateAppLinks(
        privacyPolicyUrl: String,
        termsOfServiceUrl: String,
        contactUsUrl: String,
        rateAppUrl: String,
        shareAppUrl: String
    ): Result<Unit> = runCatching {
        configRef.set(
            mapOf(
                "privacyPolicyUrl" to privacyPolicyUrl.trim(),
                "termsOfServiceUrl" to termsOfServiceUrl.trim(),
                "contactUsUrl" to contactUsUrl.trim(),
                "rateAppUrl" to rateAppUrl.trim(),
                "shareAppUrl" to shareAppUrl.trim()
            ),
            SetOptions.merge()
        ).await()
    }
}
