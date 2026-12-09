package com.example.medisync

import androidx.compose.ui.text.AnnotatedString
import com.example.medisync.model.AppConfig
import com.example.medisync.model.KhataEntryType
import com.example.medisync.ui.components.FiveFivePhoneVisualTransformation
import com.example.medisync.utils.FirestoreIdGenerator
import com.example.medisync.utils.PhoneNumberUtils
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

        val badConfig = AppConfig(privacyPolicyUrl = "not-a-url", termsOfServiceUrl = "")
        assertEquals(AppConfig.DEFAULT_PRIVACY_POLICY_URL, badConfig.resolvedPrivacyPolicyUrl())
        assertEquals(AppConfig.DEFAULT_TERMS_OF_SERVICE_URL, badConfig.resolvedTermsOfServiceUrl())

        val customConfig = AppConfig(
            privacyPolicyUrl = "https://example.com/privacy",
            termsOfServiceUrl = "https://example.com/terms",
            contactUsUrl = "mailto:support@balajimedilab.in",
            rateAppUrl = "https://play.google.com/store/apps/details?id=com.balajimedilab.app",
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
}
