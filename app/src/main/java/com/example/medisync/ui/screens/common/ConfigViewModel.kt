package com.example.medisync.ui.screens.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.medisync.model.AppConfig
import com.example.medisync.repo.ConfigRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ConfigViewModel(
    private val configRepository: ConfigRepository
) : ViewModel() {

    val appConfig: StateFlow<AppConfig> = configRepository.getConfig()
        .catch { emit(AppConfig()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppConfig()
        )

    fun updateConfig(config: AppConfig) {
        viewModelScope.launch {
            configRepository.updateConfig(config)
        }
    }

    fun updateAppLinks(
        privacyPolicyUrl: String,
        termsOfServiceUrl: String,
        contactUsUrl: String,
        rateAppUrl: String,
        shareAppUrl: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val cleanPrivacy = privacyPolicyUrl.trim()
        val cleanTerms = termsOfServiceUrl.trim()
        val cleanContact = contactUsUrl.trim()
        val cleanRate = rateAppUrl.trim()
        val cleanShare = shareAppUrl.trim()

        when {
            !AppConfig.isValidHttpsUrl(cleanPrivacy) -> {
                onResult(false, "Please enter a valid https:// Privacy Policy URL")
                return
            }
            !AppConfig.isValidHttpsUrl(cleanTerms) -> {
                onResult(false, "Please enter a valid https:// Terms of Service URL")
                return
            }
            !AppConfig.isValidContactUrl(cleanContact) -> {
                onResult(false, "Contact link must start with https://, mailto:, or tel:")
                return
            }
            !AppConfig.isValidHttpsUrl(cleanRate) -> {
                onResult(false, "Please enter a valid https:// Rate App URL")
                return
            }
            !AppConfig.isValidHttpsUrl(cleanShare) -> {
                onResult(false, "Please enter a valid https:// Share App URL")
                return
            }
        }

        viewModelScope.launch {
            val result = configRepository.updateAppLinks(
                privacyPolicyUrl = cleanPrivacy,
                termsOfServiceUrl = cleanTerms,
                contactUsUrl = cleanContact,
                rateAppUrl = cleanRate,
                shareAppUrl = cleanShare
            )
            if (result.isSuccess) {
                onResult(true, "App & legal links updated successfully")
            } else {
                onResult(
                    false,
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to update links"
                )
            }
        }
    }
}
