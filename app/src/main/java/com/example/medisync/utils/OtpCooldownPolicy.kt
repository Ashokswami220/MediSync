package com.example.medisync.utils

import kotlin.math.ceil

data class OtpCooldownRecord(
    val attempts: Int = 0,
    val lastSentAtMillis: Long = 0L,
    val nextAllowedAtMillis: Long = 0L,
    val successfulLogins: Int = 0,
    val lastLoginAtMillis: Long = 0L,
    val loginCooldownUntilMillis: Long = 0L
)

data class ActiveOtpCooldown(
    val remainingSeconds: Long = 0L,
    val isLoginLimit: Boolean = false
)

/**
 * Dual-track per-phone OTP cooldown policy:
 *
 * Track A — Resend OTP Cooldown (unverified/resend requests):
 *  - After 1st OTP: 1 min (60s)
 *  - After 2nd OTP: 3 min (180s)
 *  - After 3rd OTP: 10 min (600s)
 *  - After 4th+ OTP: 30 min (1800s)
 *  Cleared immediately on successful login (or after 2h of inactivity).
 *
 * Track B — Successful Login Limit:
 *  - Users can complete up to 3 logins without waiting on the resend cooldown.
 *  - Right when the 3rd login succeeds, a 30-minute (1800s) cooldown starts
 *    immediately from that 3rd login timestamp (not when a 4th login is attempted).
 *  - Resets cleanly once the 30-minute cooldown expires or after 2h of inactivity.
 */
object OtpCooldownPolicy {

    private val COOLDOWN_SECONDS_BY_ATTEMPT = intArrayOf(
        60,    // 1st OTP -> 1 min
        180,   // 2nd OTP -> 3 min
        600,   // 3rd OTP -> 10 min
        1800   // 4th+ OTP -> 30 min
    )

    const val MAX_COOLDOWN_SECONDS = 1800
    const val MAX_FREE_LOGINS_BEFORE_COOLDOWN = 3
    const val LOGIN_COOLDOWN_SECONDS = 1800 // 30 minutes
    const val RESET_WINDOW_MILLIS = 2L * 60L * 60L * 1000L // 2 hours

    fun cooldownSecondsForAttempt(attemptNumber: Int): Int {
        if (attemptNumber <= 0) return 0
        val index = (attemptNumber - 1).coerceAtMost(COOLDOWN_SECONDS_BY_ATTEMPT.lastIndex)
        return COOLDOWN_SECONDS_BY_ATTEMPT[index]
    }

    fun nextRecordAfterSend(
        previous: OtpCooldownRecord?,
        nowMillis: Long
    ): OtpCooldownRecord {
        val expiredSendWindow = previous == null ||
            previous.lastSentAtMillis <= 0L ||
            (nowMillis - previous.lastSentAtMillis) >= RESET_WINDOW_MILLIS
        val nextAttempts = if (expiredSendWindow) 1 else (previous.attempts + 1)
        val cooldownSec = cooldownSecondsForAttempt(nextAttempts)

        // Preserve active login track; clear expired login cooldown if it already elapsed
        val loginCooldownExpired = previous != null &&
            previous.loginCooldownUntilMillis in 1L..nowMillis
        val loginWindowExpired = previous == null ||
            previous.lastLoginAtMillis <= 0L ||
            (nowMillis - previous.lastLoginAtMillis) >= RESET_WINDOW_MILLIS

        return OtpCooldownRecord(
            attempts = nextAttempts,
            lastSentAtMillis = nowMillis,
            nextAllowedAtMillis = nowMillis + cooldownSec * 1000L,
            successfulLogins = if (loginCooldownExpired || loginWindowExpired) 0 else previous.successfulLogins,
            lastLoginAtMillis = if (loginCooldownExpired || loginWindowExpired) 0L else previous.lastLoginAtMillis,
            loginCooldownUntilMillis = if (loginCooldownExpired || loginWindowExpired) 0L else previous.loginCooldownUntilMillis
        )
    }

    fun recordAfterSuccessfulLogin(
        previous: OtpCooldownRecord?,
        nowMillis: Long
    ): OtpCooldownRecord {
        val loginCooldownExpired = previous != null &&
            previous.loginCooldownUntilMillis in 1L..nowMillis
        val loginWindowExpired = previous == null ||
            previous.lastLoginAtMillis <= 0L ||
            (nowMillis - previous.lastLoginAtMillis) >= RESET_WINDOW_MILLIS

        val nextSuccessfulLogins = if (loginCooldownExpired || loginWindowExpired) {
            1
        } else {
            previous.successfulLogins + 1
        }

        val loginCooldownUntil = if (nextSuccessfulLogins >= MAX_FREE_LOGINS_BEFORE_COOLDOWN) {
            nowMillis + LOGIN_COOLDOWN_SECONDS * 1000L
        } else {
            0L
        }

        // Clear resend OTP track on successful login; apply login-limit track immediately on 3rd login
        return OtpCooldownRecord(
            attempts = 0,
            lastSentAtMillis = 0L,
            nextAllowedAtMillis = 0L,
            successfulLogins = nextSuccessfulLogins,
            lastLoginAtMillis = nowMillis,
            loginCooldownUntilMillis = loginCooldownUntil
        )
    }

    fun recordAfterServerThrottle(
        previous: OtpCooldownRecord?,
        nowMillis: Long
    ): OtpCooldownRecord {
        return OtpCooldownRecord(
            attempts = COOLDOWN_SECONDS_BY_ATTEMPT.size,
            lastSentAtMillis = nowMillis,
            nextAllowedAtMillis = nowMillis + MAX_COOLDOWN_SECONDS * 1000L,
            successfulLogins = previous?.successfulLogins ?: 0,
            lastLoginAtMillis = previous?.lastLoginAtMillis ?: 0L,
            loginCooldownUntilMillis = previous?.loginCooldownUntilMillis ?: 0L
        )
    }

    fun activeCooldown(record: OtpCooldownRecord?, nowMillis: Long): ActiveOtpCooldown {
        if (record == null) return ActiveOtpCooldown()

        val resendDiff = record.nextAllowedAtMillis - nowMillis
        val resendRem = if (resendDiff > 0L) ceil(resendDiff / 1000.0).toLong() else 0L

        val loginDiff = record.loginCooldownUntilMillis - nowMillis
        val loginRem = if (loginDiff > 0L) ceil(loginDiff / 1000.0).toLong() else 0L

        return if (loginRem >= resendRem && loginRem > 0L) {
            ActiveOtpCooldown(remainingSeconds = loginRem, isLoginLimit = true)
        } else {
            ActiveOtpCooldown(remainingSeconds = resendRem, isLoginLimit = false)
        }
    }

    fun remainingSeconds(record: OtpCooldownRecord?, nowMillis: Long): Long {
        return activeCooldown(record, nowMillis).remainingSeconds
    }

    fun formatDuration(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0s"
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return when {
            minutes == 0L -> "${seconds}s"
            seconds == 0L -> "$minutes min"
            else -> "${minutes}m ${seconds}s"
        }
    }

    fun buildCooldownMessage(remainingSeconds: Long, isLoginLimit: Boolean = false): String {
        val approxText = if (remainingSeconds >= 60L) {
            "~${formatDuration(remainingSeconds)}"
        } else {
            formatDuration(remainingSeconds)
        }
        return if (isLoginLimit) {
            "Login limit reached. Try again in $approxText."
        } else {
            "Too many OTP requests. Try again in $approxText."
        }
    }
}
