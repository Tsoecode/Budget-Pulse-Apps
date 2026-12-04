package com.budgetpulse.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.budgetpulse.app.domain.logic.CurrencyConversion
import com.budgetpulse.app.domain.logic.EmailParser
import com.budgetpulse.app.domain.logic.InitialSyncRange
import com.budgetpulse.app.domain.logic.SyncInterval
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_prefs")

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

data class PendingCurrencyConversion(val operationId: String, val from: String, val to: String, val factor: Double)

data class EmailScanLogEntry(
    val timestamp: Long,
    val source: String,
    val success: Boolean,
    val needsRetry: Boolean = false,
    val summary: String,
    val durationMs: Long = -1L,
    val scanned: Int = -1,
    val matched: Int = -1,
    val imported: Int = -1,
    val duplicates: Int = -1,
    val senderFiltered: Int = -1,
    val unrecognized: Int = -1,
    val waitingForRates: Int = -1,
    val unsupported: Int = -1
)

data class UserPrefs(
    val isLoggedIn: Boolean = false,
    val userName: String = "",
    val userEmail: String = "",
    val currency: String = "USD",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val monthlySavingsTarget: Double = 0.0,
    // e-mail import
    val emailImportEnabled: Boolean = false,
    val imapHost: String = "imap.gmail.com",
    val imapUser: String = "",
    val hasImapPassword: Boolean = false,
    val senderKeywords: String = EmailParser.DEFAULT_SENDER_KEYWORDS.joinToString(", "),
    val emailAccountId: Long = -1L,
    val emailIntervalMinutes: Int = SyncInterval.DEFAULT.minutes,
    val initialScanDays: Int = InitialSyncRange.DEFAULT.days,
    val lastEmailSyncAt: Long = 0L,
    val lastEmailSyncMessage: String = "",
    val lastEmailAttemptAt: Long = 0L,
    val lastEmailAttemptMessage: String = "",
    val emailUidValidity: Long = 0L,
    val emailLastUid: Long = 0L,
    val emailScanHistory: List<EmailScanLogEntry> = emptyList()
)

/** Jetpack DataStore wrapper: preferences (theme, currency, savings target) + e-mail import settings. */
class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LOGGED_IN = booleanPreferencesKey("logged_in")
        val NAME = stringPreferencesKey("user_name")
        val EMAIL = stringPreferencesKey("user_email")
        val CURRENCY = stringPreferencesKey("currency")
        val THEME = stringPreferencesKey("theme_mode")
        val SAVINGS_TARGET = doublePreferencesKey("monthly_savings_target")
        val CONVERSION_OPERATION = stringPreferencesKey("currency_conversion_operation")
        val CONVERSION_FROM = stringPreferencesKey("currency_conversion_from")
        val CONVERSION_TO = stringPreferencesKey("currency_conversion_to")
        val CONVERSION_FACTOR = doublePreferencesKey("currency_conversion_factor")
        val MAIL_ENABLED = booleanPreferencesKey("mail_enabled")
        val MAIL_HOST = stringPreferencesKey("mail_host")
        val MAIL_USER = stringPreferencesKey("mail_user")
        val MAIL_PASSWORD_ENC = stringPreferencesKey("mail_password_enc")
        val MAIL_KEYWORDS = stringPreferencesKey("mail_keywords")
        val MAIL_ACCOUNT = longPreferencesKey("mail_account_id")
        val MAIL_INTERVAL = intPreferencesKey("mail_interval_minutes")
        val MAIL_INITIAL_SCAN_DAYS = intPreferencesKey("mail_initial_scan_days")
        val MAIL_LAST_SYNC = longPreferencesKey("mail_last_sync")
        val MAIL_LAST_MSG = stringPreferencesKey("mail_last_msg")
        val MAIL_LAST_ATTEMPT = longPreferencesKey("mail_last_attempt")
        val MAIL_LAST_ATTEMPT_MSG = stringPreferencesKey("mail_last_attempt_msg")
        val MAIL_SCAN_HISTORY = stringPreferencesKey("mail_scan_history")
        val MAIL_UID_VALIDITY = longPreferencesKey("mail_uid_validity")
        val MAIL_LAST_UID = longPreferencesKey("mail_last_uid")
        val MAIL_MANUAL_SCAN_PENDING = booleanPreferencesKey("mail_manual_scan_pending")
        val MAIL_MANUAL_SCAN_ATTEMPT = intPreferencesKey("mail_manual_scan_attempt")
        val MAIL_MANUAL_SCAN_ORIGINAL_DAYS = intPreferencesKey("mail_manual_scan_original_days")
    }

    val prefs: Flow<UserPrefs> = context.dataStore.data.map { it.toUserPrefs() }

    private fun Preferences.toUserPrefs(): UserPrefs {
        val d = UserPrefs()
        return UserPrefs(
            isLoggedIn = this[Keys.LOGGED_IN] ?: false,
            userName = this[Keys.NAME] ?: "",
            userEmail = this[Keys.EMAIL] ?: "",
            currency = this[Keys.CURRENCY] ?: d.currency,
            themeMode = runCatching { ThemeMode.valueOf(this[Keys.THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            monthlySavingsTarget = this[Keys.SAVINGS_TARGET] ?: 0.0,
            emailImportEnabled = this[Keys.MAIL_ENABLED] ?: false,
            imapHost = this[Keys.MAIL_HOST] ?: d.imapHost,
            imapUser = this[Keys.MAIL_USER] ?: "",
            hasImapPassword = !this[Keys.MAIL_PASSWORD_ENC].isNullOrBlank(),
            senderKeywords = this[Keys.MAIL_KEYWORDS] ?: d.senderKeywords,
            emailAccountId = this[Keys.MAIL_ACCOUNT] ?: -1L,
            emailIntervalMinutes = SyncInterval.fromMinutes(this[Keys.MAIL_INTERVAL] ?: SyncInterval.DEFAULT.minutes).minutes,
            initialScanDays = this[Keys.MAIL_INITIAL_SCAN_DAYS] ?: InitialSyncRange.DEFAULT.days,
            lastEmailSyncAt = this[Keys.MAIL_LAST_SYNC] ?: 0L,
            lastEmailSyncMessage = this[Keys.MAIL_LAST_MSG] ?: "",
            lastEmailAttemptAt = this[Keys.MAIL_LAST_ATTEMPT] ?: 0L,
            lastEmailAttemptMessage = this[Keys.MAIL_LAST_ATTEMPT_MSG] ?: "",
            emailUidValidity = this[Keys.MAIL_UID_VALIDITY] ?: 0L,
            emailLastUid = this[Keys.MAIL_LAST_UID] ?: 0L,
            emailScanHistory = decodeEmailScanHistory(this[Keys.MAIL_SCAN_HISTORY])
        )
    }

    suspend fun completeOnboarding(name: String, email: String, currency: String) {
        context.dataStore.edit {
            it[Keys.NAME] = name.trim()
            it[Keys.EMAIL] = email.trim()
            it[Keys.CURRENCY] = currency
            it[Keys.LOGGED_IN] = true
        }
        AppLog.i(AppLog.STATE, "onboarding completed")
    }

    /** Edit the account shown in Settings (name + e-mail). Nothing else is touched. */
    suspend fun updateProfile(name: String, email: String) {
        context.dataStore.edit {
            it[Keys.NAME] = name.trim()
            it[Keys.EMAIL] = email.trim()
        }
        AppLog.i(AppLog.STATE, "profile updated")
    }

    suspend fun logout() {
        context.dataStore.edit { it[Keys.LOGGED_IN] = false }
        AppLog.i(AppLog.STATE, "user logged out")
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME] = mode.name }
        AppLog.d(AppLog.STATE, "theme -> $mode")
    }

    suspend fun setCurrency(code: String) {
        context.dataStore.edit { it[Keys.CURRENCY] = code }
        AppLog.d(AppLog.STATE, "currency preference updated")
    }

    /**
     * Last step of a currency switch (the database rows were already converted): store the new currency and
     * convert the monthly savings target, in ONE DataStore edit so the two can never disagree.
     */
    /** Persist conversion intent before touching Room, so an interrupted operation can be resumed. */
    suspend fun beginCurrencyConversion(pending: PendingCurrencyConversion) {
        context.dataStore.edit { values ->
            val existing = values.pendingConversion()
            require(existing == null || existing.operationId == pending.operationId) {
                "A previous currency conversion is still awaiting recovery."
            }
            values[Keys.CONVERSION_OPERATION] = pending.operationId
            values[Keys.CONVERSION_FROM] = pending.from
            values[Keys.CONVERSION_TO] = pending.to
            values[Keys.CONVERSION_FACTOR] = pending.factor
        }
    }

    suspend fun pendingCurrencyConversion(): PendingCurrencyConversion? =
        context.dataStore.data.first().pendingConversion()

    /** Complete DataStore side idempotently; currency and savings target change atomically. */
    suspend fun finishCurrencyConversion(pending: PendingCurrencyConversion) {
        context.dataStore.edit { values ->
            require(values[Keys.CONVERSION_OPERATION] == pending.operationId) {
                "Currency conversion recovery record changed."
            }
            when (values[Keys.CURRENCY] ?: "USD") {
                pending.from -> {
                    val oldTarget = values[Keys.SAVINGS_TARGET] ?: 0.0
                    values[Keys.SAVINGS_TARGET] = CurrencyConversion.convert(oldTarget, pending.factor, pending.to)
                    values[Keys.CURRENCY] = pending.to
                }
                pending.to -> Unit // Already finalized; do not convert the target twice.
                else -> error("Currency changed during conversion recovery.")
            }
            values.remove(Keys.CONVERSION_OPERATION)
            values.remove(Keys.CONVERSION_FROM)
            values.remove(Keys.CONVERSION_TO)
            values.remove(Keys.CONVERSION_FACTOR)
        }
        AppLog.i(AppLog.STATE, "currency conversion preferences committed")
    }

    private fun Preferences.pendingConversion(): PendingCurrencyConversion? {
        val id = this[Keys.CONVERSION_OPERATION] ?: return null
        val from = this[Keys.CONVERSION_FROM] ?: return null
        val to = this[Keys.CONVERSION_TO] ?: return null
        val factor = this[Keys.CONVERSION_FACTOR] ?: return null
        return PendingCurrencyConversion(id, from, to, factor)
    }

    suspend fun setMonthlySavingsTarget(value: Double) {
        context.dataStore.edit { it[Keys.SAVINGS_TARGET] = value }
        AppLog.d(AppLog.STATE, "monthly savings target updated")
    }

    /** [encryptedPassword] == null keeps the existing password. */
    suspend fun saveEmailSettings(
        enabled: Boolean,
        host: String,
        user: String,
        encryptedPassword: String?,
        keywords: String,
        accountId: Long,
        intervalMinutes: Int,
        initialScanDays: Int = InitialSyncRange.DEFAULT.days
    ) {
        context.dataStore.edit {
            val mailboxChanged =
                (it[Keys.MAIL_HOST] ?: "imap.gmail.com") != host.trim() ||
                    (it[Keys.MAIL_USER] ?: "") != user.trim() ||
                    (it[Keys.MAIL_KEYWORDS] ?: EmailParser.DEFAULT_SENDER_KEYWORDS.joinToString(", ")) != keywords
            it[Keys.MAIL_ENABLED] = enabled
            it[Keys.MAIL_HOST] = host.trim()
            it[Keys.MAIL_USER] = user.trim()
            if (mailboxChanged) {
                it[Keys.MAIL_UID_VALIDITY] = 0L
                it[Keys.MAIL_LAST_UID] = 0L
                it.remove(Keys.MAIL_LAST_SYNC)
                it.remove(Keys.MAIL_LAST_MSG)
            }
            if (encryptedPassword != null) it[Keys.MAIL_PASSWORD_ENC] = encryptedPassword
            it[Keys.MAIL_KEYWORDS] = keywords
            it[Keys.MAIL_ACCOUNT] = accountId
            it[Keys.MAIL_INTERVAL] = SyncInterval.fromMinutes(intervalMinutes).minutes
            it[Keys.MAIL_INITIAL_SCAN_DAYS] = InitialSyncRange.fromDays(initialScanDays).days
        }
        AppLog.i(AppLog.EMAIL, "email import settings saved; enabled=$enabled")
    }

    suspend fun saveEmailScanCursor(uidValidity: Long, lastUid: Long) {
        if (uidValidity <= 0L || lastUid <= 0L) return
        context.dataStore.edit {
            it[Keys.MAIL_UID_VALIDITY] = uidValidity
            it[Keys.MAIL_LAST_UID] = lastUid
        }
    }

    /** Force the next scan to re-read the mailbox by date instead of using the incremental UID cursor. */
    suspend fun clearEmailScanCursor() {
        context.dataStore.edit {
            it.remove(Keys.MAIL_UID_VALIDITY)
            it.remove(Keys.MAIL_LAST_UID)
        }
    }

    suspend fun setInitialScanDays(days: Int) {
        context.dataStore.edit { it[Keys.MAIL_INITIAL_SCAN_DAYS] = days }
        AppLog.d(AppLog.EMAIL, "initial scan lookback updated")
    }

    suspend fun clearEmailPassword() {
        context.dataStore.edit { it.remove(Keys.MAIL_PASSWORD_ENC) }
    }

    suspend fun encryptedImapPassword(): String? = context.dataStore.data.first()[Keys.MAIL_PASSWORD_ENC]

    suspend fun setLastEmailSync(at: Long, message: String) {
        context.dataStore.edit {
            if (at == 0L) {
                it.remove(Keys.MAIL_LAST_SYNC)
                it.remove(Keys.MAIL_LAST_MSG)
            } else {
                it[Keys.MAIL_LAST_SYNC] = at
                it[Keys.MAIL_LAST_MSG] = message
            }
        }
    }

    suspend fun setLastEmailAttempt(at: Long, message: String) {
        context.dataStore.edit {
            it[Keys.MAIL_LAST_ATTEMPT] = at
            it[Keys.MAIL_LAST_ATTEMPT_MSG] = message
        }
    }

    /** Keep a small, private on-device history for the email scan report. */
    suspend fun appendEmailScanLog(entry: EmailScanLogEntry) {
        context.dataStore.edit { values ->
            val history = decodeEmailScanHistory(values[Keys.MAIL_SCAN_HISTORY])
            values[Keys.MAIL_SCAN_HISTORY] = encodeEmailScanHistory((listOf(entry) + history).take(20))
        }
    }

    private fun decodeEmailScanHistory(raw: String?): List<EmailScanLogEntry> = runCatching {
        val array = org.json.JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val summary = item.optString("summary")
            fun count(key: String, pattern: Regex): Int =
                if (item.has(key)) item.optInt(key, -1)
                else pattern.find(summary)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: -1

            EmailScanLogEntry(
                timestamp = item.optLong("timestamp"),
                source = item.optString("source", "Background"),
                success = item.optBoolean("success"),
                needsRetry = item.optBoolean("needsRetry"),
                summary = summary,
                durationMs = item.optLong("durationMs", -1L),
                scanned = count("scanned", Regex("""Scanned\s+(\d+)\s+e-mails?""", RegexOption.IGNORE_CASE)),
                matched = count("matched", Regex("""(\d+)\s+bank transaction\(s\) recognized""", RegexOption.IGNORE_CASE)),
                imported = count("imported", Regex("""(\d+)\s+added""", RegexOption.IGNORE_CASE)),
                duplicates = count("duplicates", Regex("""(\d+)\s+already imported""", RegexOption.IGNORE_CASE)),
                senderFiltered = count("senderFiltered", Regex("""(\d+)\s+ignored \(sender filter\)""", RegexOption.IGNORE_CASE)),
                unrecognized = count("unrecognized", Regex("""(\d+)\s+not recognized as transactions""", RegexOption.IGNORE_CASE)),
                waitingForRates = count("waitingForRates", Regex("""(\d+)\s+waiting for exchange rates""", RegexOption.IGNORE_CASE)),
                unsupported = count("unsupported", Regex("""(\d+)\s+skipped \(currency not supported\)""", RegexOption.IGNORE_CASE))
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeEmailScanHistory(entries: List<EmailScanLogEntry>): String =
        org.json.JSONArray().apply {
            entries.forEach { entry ->
                put(org.json.JSONObject().apply {
                    put("timestamp", entry.timestamp)
                    put("source", entry.source)
                    put("success", entry.success)
                    put("needsRetry", entry.needsRetry)
                    put("summary", entry.summary)
                    put("durationMs", entry.durationMs)
                    put("scanned", entry.scanned)
                    put("matched", entry.matched)
                    put("imported", entry.imported)
                    put("duplicates", entry.duplicates)
                    put("senderFiltered", entry.senderFiltered)
                    put("unrecognized", entry.unrecognized)
                    put("waitingForRates", entry.waitingForRates)
                    put("unsupported", entry.unsupported)
                })
            }
        }.toString()

    suspend fun setManualEmailScanPending(pending: Boolean) {
        context.dataStore.edit { it[Keys.MAIL_MANUAL_SCAN_PENDING] = pending }
    }

    suspend fun isManualEmailScanPending(): Boolean =
        context.dataStore.data.first()[Keys.MAIL_MANUAL_SCAN_PENDING] ?: false

    suspend fun setManualScanAttempt(days: Int) {
        context.dataStore.edit { it[Keys.MAIL_MANUAL_SCAN_ATTEMPT] = days }
    }

    suspend fun manualScanAttempt(): Int =
        context.dataStore.data.first()[Keys.MAIL_MANUAL_SCAN_ATTEMPT] ?: 0

    suspend fun setManualScanOriginalDays(days: Int) {
        context.dataStore.edit { it[Keys.MAIL_MANUAL_SCAN_ORIGINAL_DAYS] = days }
    }

    suspend fun manualScanOriginalDays(): Int =
        context.dataStore.data.first()[Keys.MAIL_MANUAL_SCAN_ORIGINAL_DAYS] ?: InitialSyncRange.DEFAULT.days

}
