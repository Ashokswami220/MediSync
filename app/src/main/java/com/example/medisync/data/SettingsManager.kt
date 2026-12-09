package com.example.medisync.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.medisync.utils.OtpCooldownPolicy
import com.example.medisync.utils.OtpCooldownRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "settings")

data class InitialAppSettings(
    val onboardingCompleted: Boolean = false,
    val userRole: String = "USER",
    val appearance: String = "Light"
)

class SettingsManager(private val context: Context) {
    companion object {
        val HAPTICS_KEY = booleanPreferencesKey("haptics_enabled")
        val APPEARANCE_KEY = stringPreferencesKey("appearance_theme")
        val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed_v2")
        val USER_ROLE_KEY = stringPreferencesKey("user_role")
        val LANGUAGE_KEY = stringPreferencesKey("app_language")
        val HAS_COMPLETED_PROFILE_KEY = booleanPreferencesKey("has_completed_profile")
        val OTP_COOLDOWN_MAP_KEY = stringPreferencesKey("otp_cooldown_map_v1")
    }

    val hapticsFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HAPTICS_KEY] ?: true // default true
    }

    val appearanceFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[APPEARANCE_KEY] ?: "Light"
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[ONBOARDING_COMPLETED_KEY] ?: false
    }

    val userRoleFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[USER_ROLE_KEY] ?: "USER"
    }

    val languageFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[LANGUAGE_KEY] ?: "English"
    }

    val hasCompletedProfileFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HAS_COMPLETED_PROFILE_KEY] ?: false
    }

    suspend fun readInitialSettings(): InitialAppSettings {
        val prefs = context.dataStore.data.first()
        return InitialAppSettings(
            onboardingCompleted = prefs[ONBOARDING_COMPLETED_KEY] ?: false,
            userRole = prefs[USER_ROLE_KEY] ?: "USER",
            appearance = prefs[APPEARANCE_KEY] ?: "Light"
        )
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HAPTICS_KEY] = enabled
        }
    }

    suspend fun setAppearanceTheme(theme: String) {
        context.dataStore.edit { preferences ->
            preferences[APPEARANCE_KEY] = theme
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ONBOARDING_COMPLETED_KEY] = completed
        }
    }

    suspend fun setUserRole(role: String) {
        context.dataStore.edit { preferences ->
            preferences[USER_ROLE_KEY] = role
        }
    }

    suspend fun setLanguage(language: String) {
        context.dataStore.edit { preferences ->
            preferences[LANGUAGE_KEY] = language
        }
        val tag = if (language == "Hindi") "hi" else "en"
        withContext(Dispatchers.Main) {
            val currentTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            if (!currentTags.equals(tag, ignoreCase = true)) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
        }
    }

    suspend fun setHasCompletedProfile(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HAS_COMPLETED_PROFILE_KEY] = completed
        }
    }

    private fun parseCooldownRecord(obj: JSONObject?): OtpCooldownRecord? {
        if (obj == null) return null
        return OtpCooldownRecord(
            attempts = obj.optInt("attempts", 0),
            lastSentAtMillis = obj.optLong("lastSentAtMillis", 0L),
            nextAllowedAtMillis = obj.optLong("nextAllowedAtMillis", 0L),
            successfulLogins = obj.optInt("successfulLogins", 0),
            lastLoginAtMillis = obj.optLong("lastLoginAtMillis", 0L),
            loginCooldownUntilMillis = obj.optLong("loginCooldownUntilMillis", 0L)
        )
    }

    private fun serializeCooldownRecord(record: OtpCooldownRecord): JSONObject {
        return JSONObject().apply {
            put("attempts", record.attempts)
            put("lastSentAtMillis", record.lastSentAtMillis)
            put("nextAllowedAtMillis", record.nextAllowedAtMillis)
            put("successfulLogins", record.successfulLogins)
            put("lastLoginAtMillis", record.lastLoginAtMillis)
            put("loginCooldownUntilMillis", record.loginCooldownUntilMillis)
        }
    }

    suspend fun getOtpCooldownRecord(phoneE164: String): OtpCooldownRecord? {
        if (phoneE164.isBlank()) return null
        val raw = context.dataStore.data.first()[OTP_COOLDOWN_MAP_KEY] ?: return null
        return try {
            val root = JSONObject(raw)
            parseCooldownRecord(root.optJSONObject(phoneE164))
        } catch (_: Exception) {
            null
        }
    }

    suspend fun recordOtpSent(
        phoneE164: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        var cooldownSeconds = OtpCooldownPolicy.cooldownSecondsForAttempt(1)
        context.dataStore.edit { preferences ->
            val root = runCatching {
                JSONObject(preferences[OTP_COOLDOWN_MAP_KEY] ?: "{}")
            }.getOrElse { JSONObject() }

            val prevRecord = parseCooldownRecord(root.optJSONObject(phoneE164))
            val next = OtpCooldownPolicy.nextRecordAfterSend(prevRecord, nowMillis)
            cooldownSeconds = OtpCooldownPolicy.cooldownSecondsForAttempt(next.attempts)

            root.put(phoneE164, serializeCooldownRecord(next))
            preferences[OTP_COOLDOWN_MAP_KEY] = root.toString()
        }
        return cooldownSeconds
    }

    suspend fun recordOtpLoginSuccess(
        phoneE164: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (phoneE164.isBlank()) return
        context.dataStore.edit { preferences ->
            val root = runCatching {
                JSONObject(preferences[OTP_COOLDOWN_MAP_KEY] ?: "{}")
            }.getOrElse { JSONObject() }

            val prevRecord = parseCooldownRecord(root.optJSONObject(phoneE164))
            val next = OtpCooldownPolicy.recordAfterSuccessfulLogin(prevRecord, nowMillis)
            root.put(phoneE164, serializeCooldownRecord(next))
            preferences[OTP_COOLDOWN_MAP_KEY] = root.toString()
        }
    }

    suspend fun recordOtpServerThrottle(
        phoneE164: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (phoneE164.isBlank()) return
        context.dataStore.edit { preferences ->
            val root = runCatching {
                JSONObject(preferences[OTP_COOLDOWN_MAP_KEY] ?: "{}")
            }.getOrElse { JSONObject() }

            val prevRecord = parseCooldownRecord(root.optJSONObject(phoneE164))
            val next = OtpCooldownPolicy.recordAfterServerThrottle(prevRecord, nowMillis)
            root.put(phoneE164, serializeCooldownRecord(next))
            preferences[OTP_COOLDOWN_MAP_KEY] = root.toString()
        }
    }
}
