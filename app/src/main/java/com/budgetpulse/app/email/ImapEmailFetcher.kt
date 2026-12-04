package com.budgetpulse.app.email

import com.budgetpulse.app.domain.logic.EmailParser
import com.budgetpulse.app.domain.model.RawEmail
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Date
import java.util.Properties
import javax.mail.AuthenticationFailedException
import javax.mail.Folder
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import java.security.MessageDigest
import javax.mail.search.ComparisonTerm
import javax.mail.search.ReceivedDateTerm

/** Reads the INBOX over IMAPS in READ-ONLY mode. Nothing is ever deleted, moved or marked as read. */
class ImapEmailFetcher : EmailFetcher {

    override suspend fun fetchRecent(
        config: ImapConfig,
        sinceMillis: Long,
        senderKeywords: List<String>,
        afterUid: Long,
        expectedUidValidity: Long
    ): EmailFetchResult = withContext(Dispatchers.IO) {
        val props = Properties().apply {
            setProperty("mail.store.protocol", "imaps")
            setProperty("mail.imaps.ssl.enable", "true")
            setProperty("mail.imaps.port", "993")
            setProperty("mail.imaps.connectiontimeout", "15000")
            setProperty("mail.imaps.timeout", "20000")
        }
        val store = Session.getInstance(props).getStore("imaps")
        try {
            store.connect(config.host, config.user, config.password)
        } catch (e: AuthenticationFailedException) {
            throw EmailAuthException("Login rejected. Use an app password, not your normal password.")
        } catch (e: MessagingException) {
            throw IOException("Cannot reach ${config.host}: ${e.message}", e)
        }
        try {
            val inbox = store.getFolder("INBOX")
            inbox.open(Folder.READ_ONLY)
            try {
                val uidFolder = inbox as? UIDFolder
                val uidValidity = runCatching { uidFolder?.uidValidity ?: 0L }.getOrDefault(0L)
                val uidNext = runCatching { uidFolder?.uidNext ?: -1L }.getOrDefault(-1L)
                val lastUid = when {
                    uidNext > 0L -> uidNext - 1L
                    uidFolder != null && inbox.messageCount > 0 -> runCatching {
                        uidFolder.getUID(inbox.getMessage(inbox.messageCount))
                    }.getOrDefault(0L)
                    else -> 0L
                }
                val canUseUidCursor = uidFolder != null &&
                    uidValidity > 0L &&
                    expectedUidValidity == uidValidity &&
                    afterUid > 0L &&
                    lastUid > 0L
                val found = if (canUseUidCursor) {
                    if (afterUid >= lastUid) emptyArray()
                    else uidFolder.getMessagesByUID(afterUid + 1L, lastUid)
                } else {
                    inbox.search(ReceivedDateTerm(ComparisonTerm.GE, Date(sinceMillis)))
                }
                AppLog.d(
                    AppLog.EMAIL,
                    if (canUseUidCursor) "IMAP incremental UID search returned ${found.size} new messages"
                    else "IMAP date search returned ${found.size} messages"
                )
                // Bodies are fetched only for new UID messages on periodic checks; historical scans use date search.
                val emails = found.mapNotNull { message ->
                    toRaw(message, config, uidFolder, uidValidity, senderKeywords)
                }
                EmailFetchResult(emails, uidValidity, lastUid)
            } finally {
                runCatching { inbox.close(false) }
            }
        } finally {
            runCatching { store.close() }
        }
    }

    private fun toRaw(
        m: Message,
        config: ImapConfig,
        uidFolder: UIDFolder?,
        uidValidity: Long,
        senderKeywords: List<String>
    ): RawEmail? = try {
        val headerId = m.getHeader("Message-ID")?.firstOrNull()?.trim().orEmpty()
        val first = m.from?.firstOrNull()
        val from = (first as? InternetAddress)?.let { "${it.personal.orEmpty()} <${it.address}>" } ?: first?.toString().orEmpty()
        val subject = m.subject.orEmpty()
        val received = (m.receivedDate ?: m.sentDate ?: Date()).time
        val uid = runCatching { uidFolder?.getUID(m) ?: 0L }.getOrDefault(0L)
        // Avoid downloading/parsing MIME bodies for messages the repository will discard by sender.
        val senderMatches = EmailParser.isFromBank(from, senderKeywords)
        val body = if (senderMatches) bodyText(m).take(4000) else ""
        val stableId = when {
            headerId.isNotBlank() -> headerId
            uid > 0L && uidValidity > 0L -> "imap:${config.host.lowercase()}:${config.user.lowercase()}:INBOX:$uidValidity:$uid"
            else -> "sha256:${digest(listOf(config.host.lowercase(), config.user.lowercase(), received.toString(), from, subject, body).joinToString("\u0000"))}"
        }
        RawEmail(
            messageId = stableId,
            from = from,
            subject = subject,
            body = body,
            receivedAt = received
        )
    } catch (e: Exception) {
        AppLog.w(AppLog.EMAIL, "skipping unreadable message: ${e.message}")
        null
    }

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun bodyText(part: Part): String = when {
        part.isMimeType("text/plain") -> (part.content as? String).orEmpty()
        part.isMimeType("text/html") -> stripHtml((part.content as? String).orEmpty())
        part.isMimeType("multipart/*") -> {
            val mp = part.content as Multipart
            val parts = (0 until mp.count).map { mp.getBodyPart(it) }
            if (part.isMimeType("multipart/alternative")) {
                parts.firstOrNull { it.isMimeType("text/plain") }?.let(::bodyText)
                    ?: parts.asReversed().firstOrNull { it.isMimeType("text/html") }?.let(::bodyText).orEmpty()
            } else {
                parts.map(::bodyText).filter { it.isNotBlank() }.joinToString("\n")
            }
        }
        else -> ""
    }

    private fun stripHtml(html: String): String = html
        .replace(Regex("(?is)<(script|style).*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</(?:p|div|tr|td|h[1-6])\\s*>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&")
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\n{2,}"), "\n")
        .trim()
}
