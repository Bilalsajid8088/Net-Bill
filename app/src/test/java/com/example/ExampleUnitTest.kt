package com.example

import com.example.data.BillStatus
import com.example.data.BillingFormatter
import com.example.data.MonthlyBill
import com.example.data.PaymentReceipt
import com.example.data.ReminderLanguage
import com.example.data.isAdminEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun shiftMonth_crossesYearBoundaryCorrectly() {
        assertEquals("2027-01", BillingFormatter.shiftMonth("2026-12", 1))
        assertEquals("2025-12", BillingFormatter.shiftMonth("2026-01", -1))
        assertEquals("Dec 2026", BillingFormatter.formatMonthLabel("2026-12"))
    }

    @Test
    fun buildReceiptShareText_containsEssentialDetails() {
        val receipt = PaymentReceipt(
            receiptNumber = "RCP-202612-AB12",
            clientName = "Ahmed Khan",
            connectionId = "FBR-1042",
            packageName = "30 Mbps Fiber",
            billingMonth = "2026-12",
            amountPaid = 3500L,
            billTotal = 3500L,
            remainingBalance = 0L,
            paymentMethod = "EasyPaisa",
            paidDateLabel = "10 Dec 2026"
        )
        val text = BillingFormatter.buildReceiptShareText(
            receipt = receipt,
            businessName = "Fly Eagle Net",
            supportPhone = "+92 300 1112233",
            currencySymbol = "Rs.",
            footerNote = "Thank you!"
        )
        assertTrue(text.contains("Fly Eagle Net"))
        assertTrue(text.contains("RCP-202612-AB12"))
        assertTrue(text.contains("Ahmed Khan"))
        assertTrue(text.contains("PAID IN FULL"))
        assertTrue(text.contains("Rs. 3,500"))
    }

    @Test
    fun formatWhatsAppPhone_normalizesLocalAndInternationalNumbers() {
        assertEquals("923001234567", BillingFormatter.formatWhatsAppPhone("0300-1234567"))
        assertEquals("923001234567", BillingFormatter.formatWhatsAppPhone("+92 300 1234567"))
        assertEquals("923001234567", BillingFormatter.formatWhatsAppPhone("00923001234567"))
        assertEquals("", BillingFormatter.formatWhatsAppPhone("   "))
    }

    @Test
    fun buildPaymentReminderText_supportsAllLanguages() {
        val bill = MonthlyBill(
            id = "2026-12_c1",
            clientId = "c1",
            clientName = "Bilal Ahmed",
            connectionId = "FEN-12",
            packageName = "20 Mbps Fiber",
            billingMonth = "2026-12",
            amountDue = 2500L,
            amountPaid = 0L,
            status = BillStatus.UNPAID.name
        )
        val roman = BillingFormatter.buildPaymentReminderText(
            bill = bill,
            businessName = "Fly Eagle Net",
            supportPhone = "03001234567",
            currencySymbol = "Rs.",
            language = ReminderLanguage.ROMAN_URDU
        )
        val urdu = BillingFormatter.buildPaymentReminderText(
            bill = bill,
            businessName = "Fly Eagle Net",
            supportPhone = "03001234567",
            currencySymbol = "Rs.",
            language = ReminderLanguage.URDU
        )
        assertTrue(roman.contains("Fly Eagle Net"))
        assertTrue(roman.contains("Bilal Ahmed"))
        assertTrue(roman.contains("Rs. 2,500"))
        assertTrue(urdu.contains("واجب الادا"))
        assertTrue(urdu.contains("Fly Eagle Net"))
    }

    @Test
    fun isAdminEmail_matchesCaseInsensitiveTrimmedOnly() {
        assertTrue(isAdminEmail("DrBilalSajidBhutta@gmail.com "))
        assertFalse(isAdminEmail("other@gmail.com"))
        assertFalse(isAdminEmail(null))
    }
}
