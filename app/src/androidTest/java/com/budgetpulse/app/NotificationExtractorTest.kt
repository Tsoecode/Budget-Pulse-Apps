package com.budgetpulse.app

import android.app.Notification
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.arb.listener.extractor.NotificationExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationExtractorTest {
    @Test
    fun prefersFullTextLinesOverShortTextAndDoesNotTruncate() {
        val fullBody = "Transfer completed: " + "x".repeat(8_000)
        val notification = Notification().apply {
            extras = Bundle().apply {
                putCharSequence(Notification.EXTRA_TITLE, "Transfer")
                putCharSequence(Notification.EXTRA_TEXT, "Short preview")
                putCharSequenceArray(Notification.EXTRA_TEXT_LINES, arrayOf("Line one", fullBody))
            }
        }

        val extracted = requireNotNull(NotificationExtractor.extract("id.co.bank", notification, 123L, "Bank"))
        assertEquals("Line one\n$fullBody", extracted.body)
        assertTrue(extracted.body.length > 8_000)
    }

    @Test
    fun prefersBigTextWhenBothLinesAndBigTextExist() {
        val notification = Notification().apply {
            extras = Bundle().apply {
                putCharSequence(Notification.EXTRA_BIG_TEXT, "Full transaction details")
                putCharSequenceArray(Notification.EXTRA_TEXT_LINES, arrayOf("Inbox line"))
            }
        }
        assertEquals("Full transaction details", NotificationExtractor.extract("id.co.bank", notification, 123L, "Bank")?.body)
    }
}
