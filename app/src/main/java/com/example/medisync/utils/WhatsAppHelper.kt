package com.example.medisync.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import com.example.medisync.model.AppConfig
import com.example.medisync.model.KhataEntryType
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

object WhatsAppHelper {

    private val indianLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    fun formatRupees(amount: Double): String {
        val absAmount = abs(amount)
        val formatter = NumberFormat.getNumberInstance(indianLocale).apply {
            val isWhole = absAmount % 1.0 == 0.0
            minimumFractionDigits = if (isWhole) 0 else 2
            maximumFractionDigits = 2
        }
        return "₹${formatter.format(absAmount)}"
    }

    fun buildEntryMessage(
        customerName: String,
        entryType: KhataEntryType,
        amount: Double,
        note: String,
        paymentMode: String,
        newBalance: Double,
        isHindi: Boolean,
        appUrl: String = AppConfig.DEFAULT_SHARE_APP_URL
    ): String {
        val formattedAmt = formatRupees(amount)
        val formattedBal = formatRupees(newBalance)
        val cleanName = customerName.ifBlank { if (isHindi) "ग्राहक" else "Customer" }

        return if (isHindi) {
            val actionLine = when (entryType) {
                KhataEntryType.DEBIT -> "नई उधार प्रविष्टि: $formattedAmt"
                KhataEntryType.CREDIT -> {
                    val modePart = if (paymentMode.isNotBlank()) " ($paymentMode)" else ""
                    "भुगतान प्राप्त: $formattedAmt$modePart"
                }
            }
            val noteLine = if (note.isNotBlank()) "\nविवरण: $note" else ""
            val balanceLine = when {
                newBalance > 0.0 -> "कुल बकाया राशि: $formattedBal"
                newBalance < 0.0 -> "कुल अग्रिम (एडवांस): $formattedBal"
                else -> "कुल बकाया: ₹0 (हिसाब चुकता)"
            }
            "नमस्ते $cleanName जी,\n" +
                "Shree BalaJi Medical & Labs\n\n" +
                "$actionLine$noteLine\n" +
                "$balanceLine\n\n" +
                "अपनी रिपोर्ट्स BalaJi MediLab ऐप पर देखें:\n$appUrl"
        } else {
            val actionLine = when (entryType) {
                KhataEntryType.DEBIT -> "New Debt Entry: $formattedAmt"
                KhataEntryType.CREDIT -> {
                    val modePart = if (paymentMode.isNotBlank()) " ($paymentMode)" else ""
                    "Payment Received: $formattedAmt$modePart"
                }
            }
            val noteLine = if (note.isNotBlank()) "\nNote: $note" else ""
            val balanceLine = when {
                newBalance > 0.0 -> "Total Pending Balance: $formattedBal"
                newBalance < 0.0 -> "Total Advance Balance: $formattedBal"
                else -> "Total Balance: ₹0 (Settled)"
            }
            "Namaste $cleanName,\n" +
                "Shree BalaJi Medical & Labs\n\n" +
                "$actionLine$noteLine\n" +
                "$balanceLine\n\n" +
                "View your reports on BalaJi MediLab:\n$appUrl"
        }
    }

    fun buildReminderMessage(
        customerName: String,
        pendingAmount: Double,
        isHindi: Boolean,
        appUrl: String = AppConfig.DEFAULT_SHARE_APP_URL
    ): String {
        val formattedAmt = formatRupees(pendingAmount)
        val cleanName = customerName.ifBlank { if (isHindi) "ग्राहक" else "Customer" }

        return if (isHindi) {
            "नमस्ते $cleanName जी,\n" +
                "Shree BalaJi Medical & Labs से विनम्र अनुस्मारक।\n\n" +
                "आपकी कुल बकाया राशि: $formattedAmt है। कृपया सुविधा अनुसार भुगतान करें।\n\n" +
                "धन्यवाद!\n$appUrl"
        } else {
            "Namaste $cleanName,\n" +
                "Friendly reminder from Shree BalaJi Medical & Labs.\n\n" +
                "Your current pending balance is $formattedAmt. Kindly settle at your convenience.\n\n" +
                "Thank you!\n$appUrl"
        }
    }

    fun openWhatsAppChat(context: Context, phone: String, message: String): Boolean {
        val digits = PhoneNumberUtils.toWhatsAppDigits(phone)
        if (digits.length < 10) {
            GlobalToastManager.showToast("Invalid phone number for WhatsApp", Icons.Default.Info)
            return false
        }

        val url = "https://wa.me/$digits?text=${Uri.encode(message)}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            GlobalToastManager.showToast("WhatsApp is not installed on this device", Icons.Default.Info)
            false
        } catch (e: Exception) {
            GlobalToastManager.showToast(
                e.localizedMessage ?: "Could not open WhatsApp",
                Icons.Default.Info
            )
            false
        }
    }
}
