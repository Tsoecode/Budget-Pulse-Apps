package com.budgetpulse.app.data.repository

import androidx.room.withTransaction
import com.budgetpulse.app.data.local.AppDatabase
import com.budgetpulse.app.data.prefs.PendingCurrencyConversion
import com.budgetpulse.app.data.prefs.UserPreferencesRepository
import com.budgetpulse.app.data.local.CurrencyConversionMarkerEntity
import com.budgetpulse.app.domain.logic.CurrencyConversion
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** What the user is shown before anything is changed. */
data class ConversionPreview(
    val from: String,
    val to: String,
    /** 1 [from] = [factor] [to] */
    val factor: Double,
    val updatedLabel: String,
    val provider: String
)

data class ConversionSummary(val transactions: Int, val accounts: Int, val limits: Int, val goals: Int, val factor: Double)

/**
 * Converts EVERYTHING that holds money (transactions, account balances, category limits, savings goals and
 * the monthly savings target) from the current currency to a new one, using the live rates of the same
 * exchange-rate API the Market tab uses.
 *
 *  - [preview] fetches the freshest rate and refuses to continue on stale/offline data,
 *  - [convertAll] changes all Room tables inside ONE database transaction (all-or-nothing) and then stores
 *    the new currency in DataStore,
 *  - both share [lock] with the e-mail importer so a background sync can never insert a row half-way through.
 */
class CurrencyConversionRepository(
    private val database: AppDatabase,
    private val prefs: UserPreferencesRepository,
    private val rates: CurrencyRepository,
    private val lock: Mutex
) {
    suspend fun preview(to: String): Result<ConversionPreview> {
        reconcilePending().getOrElse { return Result.failure(it) }
        val from = prefs.prefs.first().currency
        if (from == to) return Result.failure(IllegalArgumentException("Your data is already in $to."))
        val table = rates.getRates(from, forceRefresh = true).getOrElse { return Result.failure(it) }
        if (table.stale) {
            return Result.failure(IOException("Cannot reach the exchange-rate service right now. Connect to the internet and try again."))
        }
        val factor = CurrencyConversion.factor(table.rates, from, to)
            ?: return Result.failure(IOException("No exchange rate is available for $to."))
        AppLog.i(AppLog.NET, "conversion preview rate loaded")
        return Result.success(ConversionPreview(from, to, factor, table.updatedLabel, table.provider))
    }

    suspend fun convertAll(preview: ConversionPreview): Result<ConversionSummary> = lock.withLock {
        try {
            reconcilePendingLocked().getOrElse { return@withLock Result.failure(it) }
            val current = prefs.prefs.first().currency
            if (current != preview.from) {
                return@withLock Result.failure(IllegalStateException("The currency changed in the meantime. Please try again."))
            }
            val pending = PendingCurrencyConversion(java.util.UUID.randomUUID().toString(), preview.from, preview.to, preview.factor)
            prefs.beginCurrencyConversion(pending)
            val summary = applyRoomConversion(pending)
            prefs.finishCurrencyConversion(pending)
            AppLog.i(AppLog.DB, "currency conversion completed")
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e(AppLog.DB, "currency conversion needs recovery; retry or restart the app to resume safely", e)
            Result.failure(IllegalStateException("Currency conversion could not finish. Your data is protected; retry the conversion or reopen the app to recover it.", e))
        }
    }

    /** Call at app startup as well as before conversion UI actions. Safe to retry after process death. */
    suspend fun reconcilePending(): Result<Unit> = lock.withLock { reconcilePendingLocked() }

    private suspend fun reconcilePendingLocked(): Result<Unit> = try {
        val pending = prefs.pendingCurrencyConversion() ?: return Result.success(Unit)
        applyRoomConversion(pending)
        prefs.finishCurrencyConversion(pending)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.e(AppLog.DB, "pending currency conversion recovery failed", e)
        Result.failure(IllegalStateException("A previous currency conversion is still being recovered. Please retry; no conversion will be applied twice.", e))
    }

    private suspend fun applyRoomConversion(pending: PendingCurrencyConversion): ConversionSummary {
        val digits = CurrencyConversion.fractionDigits(pending.to)
        return database.withTransaction {
            if (database.currencyConversionDao().marker()?.operationId == pending.operationId) {
                return@withTransaction ConversionSummary(0, 0, 0, 0, pending.factor)
            }
            val summary = ConversionSummary(
                transactions = database.transactionDao().convertAll(pending.factor, digits),
                accounts = database.accountDao().convertAll(pending.factor, digits),
                limits = database.budgetDao().convertAll(pending.factor, digits),
                goals = database.goalDao().convertAll(pending.factor, digits),
                factor = pending.factor
            )
            database.notificationDao().convertAll(pending.factor, digits)
            database.currencyConversionDao().setMarker(CurrencyConversionMarkerEntity(operationId = pending.operationId))
            summary
        }
    }
}
