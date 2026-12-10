package com.example.medisync.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.medisync.AppVisibilityTracker
import com.example.medisync.MainActivity
import com.example.medisync.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class MediSyncMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return

        val phone = FirebaseAuth.getInstance().currentUser?.phoneNumber.orEmpty()
        val userDocId = FirestoreIdGenerator.userDocId(phone) ?: return

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(userDocId)
            .update("fcmToken", token)
            .addOnFailureListener { e ->
                Log.d(TAG, "Deferred FCM token sync for $userDocId: ${e.localizedMessage}")
            }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        createNotificationChannel(applicationContext)

        // Ensure report notifications are only displayed to the intended logged-in patient
        // (prevents an Admin or another user signed in on the same device from seeing them).
        val currentPhone = FirebaseAuth.getInstance().currentUser?.phoneNumber.orEmpty()
        val currentUserDocId = FirestoreIdGenerator.userDocId(currentPhone)
        val targetUserUid = remoteMessage.data["targetUserUid"].orEmpty().trim()
        if (currentUserDocId.isNullOrBlank()) {
            Log.d(TAG, "Ignoring push notification while no user is signed in")
            return
        }
        if (targetUserUid.isNotBlank() && targetUserUid != currentUserDocId) {
            Log.d(TAG, "Ignoring push notification meant for $targetUserUid (active user: $currentUserDocId)")
            return
        }

        val title = remoteMessage.notification?.title
            ?: remoteMessage.data["title"]
            ?: "New Report Uploaded"
        val body = remoteMessage.notification?.body
            ?: remoteMessage.data["body"]
            ?: remoteMessage.data["documentName"]?.takeIf { it.isNotBlank() }?.let {
                "A new report '$it' has been uploaded for you."
            }
            ?: "A new report has been uploaded for you."

        // Industry-standard foreground UX: suppress noisy OS status-bar notifications
        // while the user is actively inside the app and announce cleanly via CustomToast.
        if (AppVisibilityTracker.isForeground) {
            GlobalToastManager.showToast(
                message = body,
                icon = Icons.Default.Description,
                durationMillis = 4500L
            )
            return
        }

        showNotification(title, body, remoteMessage.data["documentId"])
    }

    private fun showNotification(title: String, body: String, documentId: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!documentId.isNullOrBlank()) {
                putExtra("documentId", documentId)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            documentId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIcon = runCatching {
            BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        }.getOrNull()

        val notification = NotificationCompat.Builder(this, REPORTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.notification_accent))
            .apply { if (largeIcon != null) setLargeIcon(largeIcon) }
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = documentId?.hashCode() ?: (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        NotificationManagerCompat.from(this).notify(notificationId, notification)
    }

    companion object {
        private const val TAG = "MediSyncFCM"
        const val REPORTS_CHANNEL_ID = "medisync_reports"
        private const val REPORTS_CHANNEL_NAME = "Lab Reports"
        private const val REPORTS_CHANNEL_DESC = "Notifications when new lab reports are uploaded"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val channel = NotificationChannel(
                    REPORTS_CHANNEL_ID,
                    REPORTS_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = REPORTS_CHANNEL_DESC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
