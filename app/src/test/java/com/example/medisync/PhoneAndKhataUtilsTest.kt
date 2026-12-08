package com.example.medisync

import com.example.medisync.model.KhataEntryType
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
