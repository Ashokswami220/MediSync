package com.example.medisync.utils

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status

/**
 * Fallback helper using Google Play Services SMS User Consent API.
 *
 * Requires ZERO SMS permissions (`READ_SMS`/`RECEIVE_SMS` are not used).
 * When Firebase's silent SMS auto-verification doesn't trigger (or an OTP SMS
 * gets routed to Spam), Play Services presents a native 1-tap system bottom sheet
 * asking the user to allow BalaJi MediLab to read that single OTP message.
 */
object SmsOtpConsentHelper {
    private const val TAG = "SmsOtpConsentHelper"
    private val SIX_DIGIT_OTP_REGEX = Regex("(?<!\\d)(\\d{6})(?!\\d)")

    /**
     * Extracts the first standalone 6-digit OTP code from an SMS body.
     */
    fun extractSixDigitOtp(smsMessage: String?): String? {
        if (smsMessage.isNullOrBlank()) return null
        return SIX_DIGIT_OTP_REGEX.find(smsMessage)?.groupValues?.getOrNull(1)
    }
}

@Composable
fun SmsUserConsentEffect(
    enabled: Boolean,
    sessionKey: String?,
    onOtpReceived: (String) -> Unit
) {
    val context = LocalContext.current
    val currentOnOtpReceived by rememberUpdatedState(onOtpReceived)
    val currentEnabled by rememberUpdatedState(enabled)

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && currentEnabled) {
            val smsMessage = result.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
            val otp = SmsOtpConsentHelper.extractSixDigitOtp(smsMessage)
            if (otp != null) {
                currentOnOtpReceived(otp)
            }
        }
    }

    DisposableEffect(enabled, sessionKey) {
        if (!enabled || sessionKey.isNullOrBlank()) {
            return@DisposableEffect onDispose { }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (!currentEnabled) return
                if (intent?.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
                val extras = intent.extras ?: return
                val status = BundleCompat.getParcelable(
                    extras,
                    SmsRetriever.EXTRA_STATUS,
                    Status::class.java
                ) ?: return

                when (status.statusCode) {
                    CommonStatusCodes.SUCCESS -> {
                        val consentIntent = BundleCompat.getParcelable(
                            extras,
                            SmsRetriever.EXTRA_CONSENT_INTENT,
                            Intent::class.java
                        ) ?: return
                        // Verify the consent activity belongs to Google Play Services
                        val resolvedPackage = consentIntent
                            .resolveActivity(context.packageManager)
                            ?.packageName
                        if (resolvedPackage == "com.google.android.gms") {
                            runCatching { consentLauncher.launch(consentIntent) }
                                .onFailure { Log.d("SmsOtpConsentHelper", "Consent launch failed: ${it.localizedMessage}") }
                        }
                    }

                    CommonStatusCodes.TIMEOUT -> {
                        Log.d("SmsOtpConsentHelper", "SMS User Consent timed out")
                    }
                }
            }
        }

        val intentFilter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
        val registered = runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                intentFilter,
                SmsRetriever.SEND_PERMISSION,
                null,
                ContextCompat.RECEIVER_EXPORTED
            )
            true
        }.getOrDefault(false)

        if (registered) {
            runCatching {
                SmsRetriever.getClient(context).startSmsUserConsent(null)
            }.onFailure {
                Log.d("SmsOtpConsentHelper", "startSmsUserConsent unavailable: ${it.localizedMessage}")
            }
        }

        onDispose {
            if (registered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }
}
