package com.budgetpulse.app.data.repository

import com.budgetpulse.app.data.prefs.EmailScanLogEntry
import com.budgetpulse.app.data.prefs.SecureStore
import com.budgetpulse.app.data.prefs.UserPreferencesRepository
import com.budgetpulse.app.domain.logic.EmailAmountConverter
import com.budgetpulse.app.domain.logic.EmailParser
import com.budgetpulse.app.domain.logic.ImportedAmount
import com.budgetpulse.app.domain.logic.InitialSyncRange
import com.budgetpulse.app.domain.model.Transaction
import com.budgetpulse.app.domain.model.TxSource
import com.budgetpulse.app.email.EmailAuthException
import com.budgetpulse.app.email.EmailFetcher
import com.budgetpulse.app.email.ImapConfig
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

data class SyncResult(
    val scanned: Int = 0,
    val matched: Int = 0,
    val imported: Int = 0,
    /** Mails in another currency that wait for exchange rates; they are picked up again on the next sync. */
    val waitingForRates: Int = 0,
    /** Mails whose currency has no exchange rate at all (skipped for good). */
    val unsupported: Int = 0,
    val senderFiltered: Int = 0,
    val unrecognized: Int = 0,
    val duplicates: Int = 0,
    val error: String? = null
) {
    val summary: String
        get() = error ?: buildString {
            append("Scanned $scanned e-mails: $matched bank transaction(s) recognized, $imported added.")
            if (duplicates > 0) append(" $duplicates already imported.")
            if (senderFiltered > 0) append(" $senderFiltered ignored (sender filter).")
            if (unrecognized > 0) append(" $unrecognized not recognized as transactions.")
            if (waitingForRates > 0) append(" $waitingForRates waiting for exchange rates.")
            if (unsupported > 0) append(" $unsupported skipped (currency not supported).")
        }
}

/**
 * Unique feature: pulls m-banking / e-wallet notification e-mails from the mailbox configured in
 * Settings and turns each one into an income or expense transaction.
 */
class EmailImportRepository(
    private val prefs: UserPreferencesRepository,
    private val secure: SecureStore,
    private val fetcher: EmailFetcher,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val currency: CurrencyRepository,
    private val lock: Mutex,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    /** Serialised with currency conversions: a sync never writes while all amounts are being converted. */
    suspend fun sync(
        allowInitialScan: Boolean = true,
        lookbackDays: Int? = null,
        source: String = "Manual"
    ): SyncResult = lock.withLock {
        val startedAt = clock()
        val result = doSync(allowInitialScan, lookbackDays)
        val finishedAt = clock()
        runCatching {
            prefs.appendEmailScanLog(
                EmailScanLogEntry(
                    timestamp = finishedAt,
                    source = source,
                    success = result.error == null,
                    needsRetry = result.waitingForRates > 0,
                    summary = result.summary,
                    durationMs = (finishedAt - startedAt).coerceAtLeast(0L),
                    scanned = result.scanned,
                    matched = result.matched,
                    imported = result.imported,
                    duplicates = result.duplicates,
                    senderFiltered = result.senderFiltered,
                    unrecognized = result.unrecognized,
                    waitingForRates = result.waitingForRates,
                    unsupported = result.unsupported
                )
            )
        }.onFailure { AppLog.w(AppLog.EMAIL, "could not save email scan report: ${it.message}") }
        result
    }

    private suspend fun doSync(allowInitialScan: Boolean, lookbackDays: Int?): SyncResult {
        val p = prefs.prefs.first()
        if (p.lastEmailSyncAt == 0L && !allowInitialScan) {
            return SyncResult(error = "Initial e-mail scan requires manual sync.")
        }
        if (!p.emailImportEnabled) return SyncResult(error = "E-mail import is switched off.")
        val encrypted = prefs.encryptedImapPassword()
        if (p.imapUser.isBlank() || encrypted.isNullOrBlank()) {
            return SyncResult(error = "Enter your e-mail address and app password in Settings first.")
        }
        val password = runCatching { secure.decrypt(encrypted) }.getOrNull()
            ?: return SyncResult(error = "Saved password could not be decrypted. Please enter it again.")

        val accountList = accounts.observeAll().first()
        val target = accountList.firstOrNull { it.id == p.emailAccountId } ?: accountList.firstOrNull()
            ?: return SyncResult(error = "Create an account first.")

        val now = clock()
        val initialRange = InitialSyncRange.fromDays(lookbackDays ?: p.initialScanDays)
        // Re-scan the selected history window on every run. This deliberately overlaps prior
        // successful syncs so later runs can recover older messages missed during transient issues.
        val since = now - initialRange.durationMs
        val keywords = p.senderKeywords.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        return try {
            AppLog.i(AppLog.EMAIL, "sync started for configured history window")
            // The UID cursor is only trusted after a successful scan (lastEmailSyncAt > 0). When history was
            // cleared that timestamp resets to 0, so the mailbox is read by date again and old mail can be recovered.
            // A request for a wider window than the configured one also falls back to a date search.
            val requestedDays = (lookbackDays ?: p.initialScanDays)
            val useUidCursor = p.lastEmailSyncAt > 0L &&
                p.emailLastUid > 0L &&
                requestedDays <= p.initialScanDays
            val fetchResult = fetcher.fetchRecent(
                config = ImapConfig(p.imapHost, p.imapUser, password),
                sinceMillis = since,
                senderKeywords = keywords,
                afterUid = if (useUidCursor) p.emailLastUid else 0L,
                expectedUidValidity = if (useUidCursor) p.emailUidValidity else 0L
            )
            val mails = fetchResult.emails
            var matched = 0
            var imported = 0
            var waiting = 0
            var unsupported = 0
            var senderFiltered = 0
            var unrecognized = 0
            var duplicates = 0
            val ratesByCurrency = HashMap<String, Map<String, Double>?>()
            for (mail in mails) {
                if (!EmailParser.isFromBank(mail.from, keywords)) {
                    senderFiltered++
                    continue
                }
                val parsed = EmailParser.parse(mail)
                if (parsed == null) {
                    unrecognized++
                    continue
                }
                matched++

                // Mail in another currency than the one chosen in Settings -> convert with the live rates.
                val code = parsed.currencyCode
                val rates = if (code != null && code != p.currency) {
                    ratesByCurrency.getOrPut(code) { currency.getRates(code).getOrNull()?.rates }
                } else null
                val money = EmailAmountConverter.toUserCurrency(parsed.amount, code, p.currency, rates)
                when (money) {
                    ImportedAmount.NeedsRates -> { waiting++; continue }
                    ImportedAmount.Unsupported -> { unsupported++; continue }
                    is ImportedAmount.Ready -> {
                        val note = if (money.note != null) parsed.description + " (" + money.note + ")" else parsed.description
                        val saved = transactions.importFromEmail(
                            Transaction(
                                accountId = target.id, type = parsed.type, amount = money.amount, category = parsed.category,
                                note = note, timestamp = mail.receivedAt, source = TxSource.EMAIL, externalId = mail.messageId
                            )
                        )
                        if (saved) imported++ else duplicates++
                    }
                }
            }
            val result = SyncResult(
                scanned = mails.size,
                matched = matched,
                imported = imported,
                waitingForRates = waiting,
                unsupported = unsupported,
                senderFiltered = senderFiltered,
                unrecognized = unrecognized,
                duplicates = duplicates
            )
            // Do not advance the cursor while rates are pending; those messages must be retried.
            prefs.setLastEmailAttempt(now, result.summary)
            if (waiting == 0) {
                prefs.setLastEmailSync(now, result.summary)
                prefs.saveEmailScanCursor(fetchResult.uidValidity, fetchResult.lastUid)
            }
            AppLog.i(AppLog.EMAIL, "sync finished: ${result.summary}")
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmailAuthException) {
            AppLog.w(AppLog.EMAIL, "auth failed")
            val message = e.message ?: "Login failed. Check your app password."
            prefs.setLastEmailAttempt(clock(), message)
            SyncResult(error = message)
        } catch (_: IOException) {
            AppLog.w(AppLog.EMAIL, "network error during email sync")
            val message = "Network error while checking email. The next background check will retry."
            prefs.setLastEmailAttempt(clock(), message)
            SyncResult(error = message)
        } catch (e: Exception) {
            AppLog.e(AppLog.EMAIL, "unexpected error", e)
            val message = "Email sync failed unexpectedly. Check your settings and try again."
            prefs.setLastEmailAttempt(clock(), message)
            SyncResult(error = message)
        }
    }

}
