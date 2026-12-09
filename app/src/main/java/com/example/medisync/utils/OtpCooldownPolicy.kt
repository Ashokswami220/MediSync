package com.example.medisync.utils

import kotlin.math.ceil

data class OtpCooldownRecord(
    val attempts: Int = 0,
    val lastSentAtMillis: Long = 0L,
    val nextAllowedAtMillis: Long = 0L
)

/**
 * Progressive per-phone OTP cooldown policy:
 *  - After 1st OTP: 1 min (60s)
 *  - After 2nd OTP: 3 min (180s)
 *  - After 3rd OTP: 10 min (600s)
 *  - After 4th+ OTP: 30 min (1800s)
 *
 * Automatically resets after [RESET_WINDOW_MILLIS] (2 hours) of inactivity
 * or immediately upon successful OTP verification.
 */
object OtpCooldownPolicy {

    private val COOLDOWN_SECONDS_BY_ATTEMPT = intArrayOf(
        60,    // 1st OTP -> 1 min
        180,   // 2nd OTP -> 3 min
        600,   // 3rd OTP -> 10 min
        1800   // 4th+ OTP -> 30 min
    )

    const val MAX_COOLDOWN_SECONDS = 1800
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
        val expiredWindow = previous == null ||
            previous.lastSentAtMillis <= 0L ||
            (nowMillis - previous.lastSentAtMillis) >= RESET_WINDOW_MILLIS
        val nextAttempts = if (expiredWindow) 1 else (previous.attempts + 1)
        val cooldownSec = cooldownSecondsForAttempt(nextAttempts)
        return OtpCooldownRecord(
            attempts = nextAttempts,
            lastSentAtMillis = nowMillis,
            nextAllowedAtMillis = nowMillis + cooldownSec * 1000L
        )
    }

    fun recordAfterServerThrottle(nowMillis: Long): OtpCooldownRecord {
        return OtpCooldownRecord(
            attempts = COOLDOWN_SECONDS_BY_ATTEMPT.size,
            lastSentAtMillis = nowMillis,
            nextAllowedAtMillis = nowMillis + MAX_COOLDOWN_SECONDS * 1000L
        )
    }

    fun remainingSeconds(record: OtpCooldownRecord?, nowMillis: Long): Long {
        if (record == null) return 0L
        val diffMillis = record.nextAllowedAtMillis - nowMillis
        if (diffMillis <= 0L) return 0L
        return ceil(diffMillis / 1000.0).toLong()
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

    fun buildCooldownMessage(remainingSeconds: Long): String {
        val approxText = if (remainingSeconds >= 60L) {
            "~${formatDuration(remainingSeconds)}"
        } else {
            formatDuration(remainingSeconds)
        }
        return "Too many OTP requests. Try again in $approxText."
    }
}
