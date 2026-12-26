package com.budgetpulse.app

import com.arb.listener.extractor.NotificationFilter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankNotificationCapturePolicyTest {
    @Test
    fun detectsSensitiveNotificationContent() {
        listOf("Your OTP code is 123456", "Enter your PIN now", "Your password reset code is here").forEach {
            assertTrue("sensitive content should be detected: $it", NotificationFilter.containsSensitiveKeyword("Security", it, DEFAULT_SENSITIVE_KEYWORDS))
        }
    }

    @Test
    fun leavesOrdinaryTransactionTextEligible() {
        assertFalse(NotificationFilter.containsSensitiveKeyword("Catatan Finansial", "Pengeluaran sebesar IDR 15,000.00 di kategori Transfer Rekening.", DEFAULT_SENSITIVE_KEYWORDS))
    }

    @Test
    fun ignoresMetadataAndGroupSummaries() {
        assertTrue(NotificationFilter.shouldIgnoreByMetadata("com.budgetpulse.app", "com.budgetpulse.app", false, false, false))
        assertTrue(NotificationFilter.shouldIgnoreByMetadata("id.co.bank", "com.budgetpulse.app", true, false, false))
        assertTrue(NotificationFilter.isSummaryText("3 pesan baru"))
    }

    companion object {
        private val DEFAULT_SENSITIVE_KEYWORDS = listOf("otp", "otp code", "kode otp", "kode verifikasi", "kode rahasia", "pin number", "pin code", "password", "token")
    }
}
