package com.arb.listener.extractor

import android.app.Notification
import androidx.core.app.NotificationCompat

data class ExtractedBankNotification(
    val packageName: String,
    val title: String,
    val body: String,
    val postTime: Long
)

/**
 * Ekstraktor notifikasi multi-field yang membaca:
 * 1) NotificationCompat.MessagingStyle (jika ada)
 * 2) EXTRA_BIG_TEXT (banyak aplikasi bank menaruh detail transaksi lengkap di BigTextStyle)
 * 3) EXTRA_TEXT_LINES (InboxStyle / notifikasi multi-baris)
 * 4) EXTRA_TEXT
 * 5) EXTRA_SUB_TEXT / EXTRA_SUMMARY_TEXT sebagai fallback terakhir
 */
object NotificationExtractor {

    fun extract(
        packageName: String,
        notification: Notification,
        postTime: Long,
        fallbackAppLabel: String
    ): ExtractedBankNotification? {
        val extras = notification.extras ?: return null
        val extraTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val extraTitleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val extraBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val extraText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val extraSubText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val extraTextLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { line -> line.isNotEmpty() } }
            ?.joinToString("\n")
            .orEmpty()

        val resolvedTitle = extraTitleBig
            .ifBlank { extraTitle }
            .ifBlank { fallbackAppLabel.ifBlank { packageName } }

        // 1) MessagingStyle (jarang dipakai bank, tapi tetap didukung penuh)
        val messagingStyle = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        }.getOrNull()
        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val latest = messagingStyle.messages.maxByOrNull { it.timestamp }
            val latestText = latest?.text?.toString()?.trim().orEmpty()
            if (latestText.isNotEmpty()) {
                return ExtractedBankNotification(
                    packageName = packageName,
                    title = resolvedTitle,
                    body = latestText,
                    postTime = postTime
                )
            }
        }

        // 2) Prioritas isi notifikasi bank: BigText > TextLines > Text > SubText
        val resolvedBody = when {
            extraBigText.isNotBlank() -> extraBigText
            extraTextLines.isNotBlank() -> extraTextLines
            extraText.isNotBlank() -> extraText
            extraSubText.isNotBlank() -> extraSubText
            else -> ""
        }

        if (resolvedBody.isBlank()) return null

        return ExtractedBankNotification(
            packageName = packageName,
            title = resolvedTitle,
            body = resolvedBody,
            postTime = postTime
        )
    }
}
