package com.example.medisync

import androidx.compose.ui.text.AnnotatedString
import com.example.medisync.model.AppConfig
import com.example.medisync.model.KhataEntryType
import com.example.medisync.ui.components.FiveFivePhoneVisualTransformation
import com.example.medisync.utils.FirestoreIdGenerator
import com.example.medisync.utils.ImageToPdfConverter
import com.example.medisync.utils.JpegPageData
import com.example.medisync.utils.NetworkUtils
import com.example.medisync.utils.OtpCooldownPolicy
import com.example.medisync.utils.PhoneNumberUtils
import com.example.medisync.utils.SmsOtpConsentHelper
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import com.example.medisync.utils.WhatsAppHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAndKhataUtilsTest {

    @Test
    fun normalizeToE164_handlesCommonIndianFormats() {
        assertEquals("+919876543210", PhoneNumberUtils.normalizeToE164("9876543210"))
        assertEquals("+919876543210", PhoneNumberUtils.normalizeToE164("09876543210"))
        assertEquals("+919876543210", PhoneNumberUtils.normalizeToE164("919876543210"))
        assertEquals("+919876543210", PhoneNumberUtils.normalizeToE164("+91 98765-43210"))
        assertEquals("+919876543210", PhoneNumberUtils.normalizeToE164("(+91) 98765 43210"))
        assertNull(PhoneNumberUtils.normalizeToE164("12345"))
        assertNull(PhoneNumberUtils.normalizeToE164(""))
    }

    @Test
    fun extractTenDigits_stripsCountryCodeAndFormatting() {
        assertEquals("9876543210", PhoneNumberUtils.extractTenDigits("+91 98765-43210"))
        assertEquals("9876543210", PhoneNumberUtils.extractTenDigits("09876543210"))
        assertEquals("9876543210", PhoneNumberUtils.extractTenDigits("919876543210"))
    }

    @Test
    fun formatForDisplay_formatsIndianNumberCleanly() {
        assertEquals("+91 98765 43210", PhoneNumberUtils.formatForDisplay("+919876543210"))
        assertEquals("+91 98765 43210", PhoneNumberUtils.formatForDisplay("9876543210"))
    }

    @Test
    fun lookupVariants_includesBothE164AndLegacyTenDigit() {
        val variants = PhoneNumberUtils.lookupVariants("+919876543210")
        assertTrue(variants.contains("+919876543210"))
        assertTrue(variants.contains("9876543210"))
    }

    @Test
    fun firestoreIdGenerator_producesReadableSafeCustomIds() {
        assertEquals("+919876543210", FirestoreIdGenerator.userDocId("98765 43210"))

        val khataId = FirestoreIdGenerator.khataEntryId(KhataEntryType.DEBIT, 500.0, 1733684710000L)
        assertTrue(khataId.contains("_DEBIT_500_"))
        assertFalse(khataId.contains("/"))

        val docId = FirestoreIdGenerator.documentId("+919876543210", "Blood / CBC Report!", 1733684710000L)
        assertTrue(docId.startsWith("919876543210_Blood_CBC_Report_"))
        assertFalse(docId.contains("/"))

        val contactId = FirestoreIdGenerator.contactId("Doctor", "Dr. Sharma", 1733684710000L)
        assertTrue(contactId.startsWith("doctor_dr_sharma_"))
        assertFalse(contactId.contains("/"))

        val reqId = FirestoreIdGenerator.deletionRequestId("+919876543210", "ACCOUNT", 1733684710000L)
        assertTrue(reqId.startsWith("919876543210_ACCOUNT_"))
        assertFalse(reqId.contains("/"))
    }

    @Test
    fun fiveFivePhoneVisualTransformation_formatsAndMapsOffsetsCleanly() {
        val empty = FiveFivePhoneVisualTransformation.filter(AnnotatedString(""))
        assertEquals("", empty.text.text)

        val five = FiveFivePhoneVisualTransformation.filter(AnnotatedString("98765"))
        assertEquals("98765", five.text.text)
        assertEquals(5, five.offsetMapping.originalToTransformed(5))
        assertEquals(5, five.offsetMapping.transformedToOriginal(5))

        val six = FiveFivePhoneVisualTransformation.filter(AnnotatedString("987654"))
        assertEquals("98765 4", six.text.text)
        assertEquals(5, six.offsetMapping.originalToTransformed(5))
        assertEquals(7, six.offsetMapping.originalToTransformed(6))
        assertEquals(5, six.offsetMapping.transformedToOriginal(5))
        assertEquals(5, six.offsetMapping.transformedToOriginal(6))
        assertEquals(6, six.offsetMapping.transformedToOriginal(7))

        val ten = FiveFivePhoneVisualTransformation.filter(AnnotatedString("9876543210"))
        assertEquals("98765 43210", ten.text.text)
        assertEquals(11, ten.offsetMapping.originalToTransformed(10))
        assertEquals(10, ten.offsetMapping.transformedToOriginal(11))
    }

    @Test
    fun appConfig_validatesHttpsLegalUrlsAndFallsBackSafely() {
        assertTrue(AppConfig.isValidHttpsUrl("https://balajimedilab.in/privacy"))
        assertFalse(AppConfig.isValidHttpsUrl("http://balajimedilab.in/privacy"))
        assertFalse(AppConfig.isValidHttpsUrl("https://invalid"))
        assertFalse(AppConfig.isValidHttpsUrl("https://bad url.com/test"))

        val badConfig = AppConfig(
            privacyPolicyUrl = "not-a-url",
            termsOfServiceUrl = "",
            shareAppUrl = AppConfig.LEGACY_SHARE_APP_URL
        )
        assertEquals(AppConfig.DEFAULT_PRIVACY_POLICY_URL, badConfig.resolvedPrivacyPolicyUrl())
        assertEquals(AppConfig.DEFAULT_TERMS_OF_SERVICE_URL, badConfig.resolvedTermsOfServiceUrl())
        assertEquals(AppConfig.DEFAULT_SHARE_APP_URL, badConfig.resolvedShareAppUrl())

        val customConfig = AppConfig(
            privacyPolicyUrl = "https://example.com/privacy",
            termsOfServiceUrl = "https://example.com/terms",
            contactUsUrl = "mailto:support@balajimedilab.in",
            rateAppUrl = "https://play.google.com/store/apps/details?id=com.pixxelight.balajimedilab",
            shareAppUrl = "https://balajimedilab.in/app"
        )
        assertEquals("https://example.com/privacy", customConfig.resolvedPrivacyPolicyUrl())
        assertEquals("https://example.com/terms", customConfig.resolvedTermsOfServiceUrl())
        assertEquals("mailto:support@balajimedilab.in", customConfig.resolvedContactUsUrl())
        assertEquals("https://balajimedilab.in/app", customConfig.resolvedShareAppUrl())

        assertTrue(AppConfig.isValidContactUrl("https://wa.me/919876543210"))
        assertTrue(AppConfig.isValidContactUrl("mailto:help@balajimedilab.in"))
        assertTrue(AppConfig.isValidContactUrl("tel:+919876543210"))
        assertFalse(AppConfig.isValidContactUrl("random-text"))
    }

    @Test
    fun otpCooldownPolicy_escalates1m3m10m30mAndResetsAfterWindow() {
        val t0 = 1_700_000_000_000L
        val r1 = OtpCooldownPolicy.nextRecordAfterSend(null, t0)
        assertEquals(1, r1.attempts)
        assertEquals(60L, OtpCooldownPolicy.remainingSeconds(r1, t0))

        val t1 = t0 + 61_000L
        val r2 = OtpCooldownPolicy.nextRecordAfterSend(r1, t1)
        assertEquals(2, r2.attempts)
        assertEquals(180L, OtpCooldownPolicy.remainingSeconds(r2, t1))

        val t2 = t1 + 181_000L
        val r3 = OtpCooldownPolicy.nextRecordAfterSend(r2, t2)
        assertEquals(3, r3.attempts)
        assertEquals(600L, OtpCooldownPolicy.remainingSeconds(r3, t2))

        val t3 = t2 + 601_000L
        val r4 = OtpCooldownPolicy.nextRecordAfterSend(r3, t3)
        assertEquals(4, r4.attempts)
        assertEquals(1800L, OtpCooldownPolicy.remainingSeconds(r4, t3))

        // 5th+ stays capped at 30 min
        val t4 = t3 + 1801_000L
        val r5 = OtpCooldownPolicy.nextRecordAfterSend(r4, t4)
        assertEquals(1800L, OtpCooldownPolicy.remainingSeconds(r5, t4))

        // After 2-hour reset window, starts fresh at 1 min
        val tFresh = t4 + OtpCooldownPolicy.RESET_WINDOW_MILLIS + 1000L
        val rFresh = OtpCooldownPolicy.nextRecordAfterSend(r5, tFresh)
        assertEquals(1, rFresh.attempts)
        assertEquals(60L, OtpCooldownPolicy.remainingSeconds(rFresh, tFresh))

        assertEquals("45s", OtpCooldownPolicy.formatDuration(45))
        assertEquals("3 min", OtpCooldownPolicy.formatDuration(180))
        assertEquals("2m 45s", OtpCooldownPolicy.formatDuration(165))
        assertTrue(OtpCooldownPolicy.buildCooldownMessage(180).contains("~3 min"))
    }

    @Test
    fun otpCooldownPolicy_allows3FreeLoginsThenStarts30MinCooldownImmediatelyOn3rdLogin() {
        val t0 = 1_700_000_000_000L

        // Login #1: sends OTP (1m resend cooldown), then verifies -> resend cleared, 0s wait!
        val sent1 = OtpCooldownPolicy.nextRecordAfterSend(null, t0)
        assertEquals(60L, OtpCooldownPolicy.remainingSeconds(sent1, t0))
        val login1 = OtpCooldownPolicy.recordAfterSuccessfulLogin(sent1, t0 + 5_000L)
        assertEquals(1, login1.successfulLogins)
        assertEquals(0L, OtpCooldownPolicy.remainingSeconds(login1, t0 + 6_000L))

        // Login #2 immediately after logout: 0s wait after verifying too!
        val sent2 = OtpCooldownPolicy.nextRecordAfterSend(login1, t0 + 10_000L)
        assertEquals(1, sent2.attempts) // resend track started fresh
        val login2 = OtpCooldownPolicy.recordAfterSuccessfulLogin(sent2, t0 + 15_000L)
        assertEquals(2, login2.successfulLogins)
        assertEquals(0L, OtpCooldownPolicy.remainingSeconds(login2, t0 + 16_000L))

        // Login #3 immediately after logout: 30-min cooldown starts RIGHT AT login #3!
        val sent3 = OtpCooldownPolicy.nextRecordAfterSend(login2, t0 + 20_000L)
        val login3Time = t0 + 25_000L
        val login3 = OtpCooldownPolicy.recordAfterSuccessfulLogin(sent3, login3Time)
        assertEquals(3, login3.successfulLogins)

        // Immediately at login3Time -> full 30 min (1800s) active
        val activeAtLogin3 = OtpCooldownPolicy.activeCooldown(login3, login3Time)
        assertTrue(activeAtLogin3.isLoginLimit)
        assertEquals(1800L, activeAtLogin3.remainingSeconds)

        // 10 minutes later (when user tries 4th login) -> 20 min (1200s) left, proving timer started on 3rd login!
        val activeAfter10Min = OtpCooldownPolicy.activeCooldown(login3, login3Time + 600_000L)
        assertTrue(activeAfter10Min.isLoginLimit)
        assertEquals(1200L, activeAfter10Min.remainingSeconds)
        assertTrue(
            OtpCooldownPolicy.buildCooldownMessage(activeAfter10Min.remainingSeconds, isLoginLimit = true)
                .contains("~20 min")
        )

        // 31 minutes later -> cooldown expired, user gets 3 fresh logins again
        val afterCooldown = login3Time + 31 * 60_000L
        assertEquals(0L, OtpCooldownPolicy.remainingSeconds(login3, afterCooldown))
        val login4 = OtpCooldownPolicy.recordAfterSuccessfulLogin(login3, afterCooldown)
        assertEquals(1, login4.successfulLogins)
        assertEquals(0L, OtpCooldownPolicy.remainingSeconds(login4, afterCooldown))
    }

    @Test
    fun networkUtils_identifiesNetworkErrorsAccurately() {
        assertTrue(NetworkUtils.isNetworkError(UnknownHostException("Unable to resolve host")))
        assertTrue(NetworkUtils.isNetworkError(RuntimeException("wrapper", SocketTimeoutException("timeout"))))
        assertFalse(NetworkUtils.isNetworkError(IllegalArgumentException("corrupt pdf header")))
        assertFalse(NetworkUtils.isNetworkError(null))
    }

    @Test
    fun imageToPdfConverter_sampleSizePlacementAndValid5PageDctPdf() {
        // 12MP portrait phone photo (3000x4000): full-res decode at 2400px target, downsampled at 1600px
        assertEquals(1, ImageToPdfConverter.calculateSampleSize(3000, 4000, 2400))
        assertEquals(2, ImageToPdfConverter.calculateSampleSize(6000, 8000, 2400))
        assertEquals(2, ImageToPdfConverter.calculateSampleSize(3000, 4000, 1600))
        assertEquals(1, ImageToPdfConverter.calculateSampleSize(1200, 1600, 1600))
        assertEquals(4, ImageToPdfConverter.calculateSampleSize(6000, 8000, 1600))

        // Aspect-fit placement stays inside A4 bounds with margin
        val portrait = ImageToPdfConverter.calculateA4Placement(1200, 1600)
        assertTrue(portrait.left >= 15.99 && portrait.bottom >= 15.99)
        assertTrue(portrait.left + portrait.width <= 595.01)
        assertTrue(portrait.bottom + portrait.height <= 842.01)

        val landscape = ImageToPdfConverter.calculateA4Placement(1600, 900)
        assertTrue(landscape.left >= 15.99 && landscape.bottom >= 15.99)
        assertTrue(landscape.width > landscape.height)

        // Build a 5-page PDF with mock 200 KB JPEG streams -> total PDF must be ~1.0 MB (< 1.05 MB!)
        val fakeJpeg = ByteArray(200_000) { 0x5A }
        val pages = List(5) { JpegPageData(jpegBytes = fakeJpeg, width = 1200, height = 1600) }
        val baos = ByteArrayOutputStream()
        ImageToPdfConverter.writeJpegPagesToPdf(pages, baos)
        val pdfBytes = baos.toByteArray()

        // Verify near-zero overhead (5 * 200KB = 1,000,000 bytes; PDF wrapper < 5 KB!)
        assertTrue(pdfBytes.size in 1_000_000..1_010_000)

        val pdfText = String(pdfBytes, Charsets.ISO_8859_1)
        assertTrue(pdfText.startsWith("%PDF-1.4\n"))
        assertTrue(pdfText.contains("/Type /Pages /Kids [3 0 R 6 0 R 9 0 R 12 0 R 15 0 R] /Count 5"))
        assertTrue(pdfText.contains("/Filter /DCTDecode /Length 200000"))
        assertTrue(pdfText.endsWith("%%EOF\n"))

        // Verify xref byte offset actually points to "xref\n"
        val startXrefIdx = pdfText.lastIndexOf("startxref\n")
        assertTrue(startXrefIdx > 0)
        val xrefOffset = pdfText.substring(startXrefIdx + "startxref\n".length)
            .lineSequence().first().trim().toInt()
        assertEquals("xref\n", String(pdfBytes, xrefOffset, 5, Charsets.US_ASCII))

        assertEquals("1.50 MB", ImageToPdfConverter.formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("500 KB", ImageToPdfConverter.formatFileSize(500 * 1024L))
    }

    @Test
    fun whatsAppMessage_formatsRupeesAndBalanceInEnglishAndHindi() {
        val englishMsg = WhatsAppHelper.buildEntryMessage(
            customerName = "Ramesh Kumar",
            entryType = KhataEntryType.DEBIT,
            amount = 450.0,
            note = "Medicines",
            paymentMode = "",
            newBalance = 1250.0,
            isHindi = false
        )
        assertTrue(englishMsg.contains("Ramesh Kumar"))
        assertTrue(englishMsg.contains("₹450"))
        assertTrue(englishMsg.contains("₹1,250"))
        assertTrue(englishMsg.contains("Medicines"))

        val hindiMsg = WhatsAppHelper.buildEntryMessage(
            customerName = "रमेश",
            entryType = KhataEntryType.CREDIT,
            amount = 500.0,
            note = "",
            paymentMode = "UPI",
            newBalance = 0.0,
            isHindi = true
        )
        assertTrue(hindiMsg.contains("रमेश"))
        assertTrue(hindiMsg.contains("₹500"))
        assertTrue(hindiMsg.contains("UPI"))
        assertTrue(hindiMsg.contains("हिसाब चुकता"))
    }

    @Test
    fun smsOtpConsentHelper_extractsSixDigitOtpFromFirebaseMessages() {
        assertEquals(
            "011663",
            SmsOtpConsentHelper.extractSixDigitOtp("011663 is your verification code.\nZSgxcp+GqS+")
        )
        assertEquals(
            "791784",
            SmsOtpConsentHelper.extractSixDigitOtp("791784 is your verification code for BalaJi MediLab.")
        )
        assertEquals(
            "482910",
            SmsOtpConsentHelper.extractSixDigitOtp("Your OTP is 482910. Valid for 5 minutes. Call 9876543210 for help.")
        )
        assertEquals(null, SmsOtpConsentHelper.extractSixDigitOtp("No code here 12345 or 1234567"))
        assertEquals(null, SmsOtpConsentHelper.extractSixDigitOtp(""))
        assertEquals(null, SmsOtpConsentHelper.extractSixDigitOtp(null))
    }
}
