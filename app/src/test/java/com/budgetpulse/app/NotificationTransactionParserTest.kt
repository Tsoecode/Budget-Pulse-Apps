package com.budgetpulse.app

import com.budgetpulse.app.domain.logic.NotificationTransactionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationTransactionParserTest {
    @Test
    fun acceptsBankAppAndClearlyParsedTransaction() {
        val result = NotificationTransactionParser.parse(
            packageName = "com.bankbca.mobile",
            appName = "BCA mobile",
            title = "Debit transaction",
            text = "Payment successful Rp 25.000 at Corner Shop"
        )
        assertTrue(result != null)
        assertEquals("IDR", result?.currencyCode)
        assertEquals(25000.0, result?.amount ?: 0.0, 0.001)
    }

    @Test
    fun rejectsUnrecognizedAppEvenWhenTextLooksLikeTransaction() {
        assertNull(NotificationTransactionParser.parse("com.social.app", "Social", "Debit", "Payment successful USD 10.00"))
    }

    @Test
    fun rejectsAmbiguousOrNonTransactionContent() {
        assertNull(NotificationTransactionParser.parse("com.bankbca.mobile", "BCA mobile", "Alert", "Transfer masuk Rp 50.000, lalu pembayaran berhasil Rp 20.000"))
        assertNull(NotificationTransactionParser.parse("com.bankbca.mobile", "BCA mobile", "OTP", "Kode OTP 123456"))
    }

    @Test
    fun rejectsUnknownCurrencyInsteadOfAssumingCurrentCurrency() {
        assertNull(NotificationTransactionParser.parse("com.bankbca.mobile", "BCA mobile", "Debit", "Payment successful CHF 10.00"))
    }
}
