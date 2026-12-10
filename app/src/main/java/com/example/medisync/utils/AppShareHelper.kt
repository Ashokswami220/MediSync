package com.example.medisync.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import com.example.medisync.R

/**
 * Shared entry point for sharing the app link across TopBars and Settings/Profile so
 * every share button uses the exact same branded copy and dynamic Firestore URL.
 */
object AppShareHelper {

    fun shareApp(context: Context, shareAppUrl: String) {
        val cleanUrl = shareAppUrl.trim()
        val shareText = context.getString(R.string.share_app_message, cleanUrl)
        val shareSubject = context.getString(R.string.app_name)
        val chooserTitle = context.getString(R.string.share_app_chooser_title)

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, shareSubject)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }

        try {
            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
        } catch (_: ActivityNotFoundException) {
            GlobalToastManager.showToast(
                message = "Unable to open share sheet",
                icon = Icons.Default.Info
            )
        }
    }
}
