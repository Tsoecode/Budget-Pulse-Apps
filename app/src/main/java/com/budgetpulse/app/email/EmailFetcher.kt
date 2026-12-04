package com.budgetpulse.app.email

import com.budgetpulse.app.domain.model.RawEmail

data class ImapConfig(val host: String, val user: String, val password: String)

class EmailAuthException(message: String) : Exception(message)

data class EmailFetchResult(
    val emails: List<RawEmail>,
    val uidValidity: Long,
    /** Highest existing UID when the mailbox snapshot was taken. */
    val lastUid: Long
)

/** Abstraction over the mail server so it can be tested with a fake. */
interface EmailFetcher {
    /** Fetch by date for full scans, or only UIDs newer than [afterUid] when UID validity matches. */
    suspend fun fetchRecent(
        config: ImapConfig,
        sinceMillis: Long,
        senderKeywords: List<String>,
        afterUid: Long = 0L,
        expectedUidValidity: Long = 0L
    ): EmailFetchResult
}
