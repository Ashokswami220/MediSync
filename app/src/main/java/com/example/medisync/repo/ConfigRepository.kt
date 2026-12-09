package com.example.medisync.repo

import com.example.medisync.model.AppConfig
import kotlinx.coroutines.flow.Flow

interface ConfigRepository {
    fun getConfig(): Flow<AppConfig>
    suspend fun updateConfig(config: AppConfig): Result<Unit>
    suspend fun updateAppLinks(
        privacyPolicyUrl: String,
        termsOfServiceUrl: String,
        contactUsUrl: String,
        rateAppUrl: String,
        shareAppUrl: String
    ): Result<Unit>
}
