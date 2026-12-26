package com.budgetpulse.app.data.repository

import com.budgetpulse.app.data.local.PendingTransactionDao
import com.budgetpulse.app.data.local.PendingTransactionEntity
import com.budgetpulse.app.data.prefs.UserPreferencesRepository
import com.budgetpulse.app.domain.logic.ImportedAmountConverter
import com.budgetpulse.app.domain.logic.ImportedAmount
import com.budgetpulse.app.domain.model.PendingTransaction
import com.budgetpulse.app.domain.model.Transaction
import com.budgetpulse.app.domain.model.TxSource
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class PendingTransactionRepository(
    private val dao: PendingTransactionDao,
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val prefs: UserPreferencesRepository,
    private val currency: CurrencyRepository
) {
    fun observeAll(): Flow<List<PendingTransaction>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun suggest(item: PendingTransaction) {
        dao.insert(item.toEntity())
    }

    suspend fun dismiss(id: String) { dao.delete(id) }

    suspend fun find(id: String): PendingTransaction? = dao.getAll().firstOrNull { it.id == id }?.toDomain()

    suspend fun import(id: String): Result<Long> = runCatching {
        val item = find(id)
            ?: error("This suggestion is no longer available.")
        val account = accounts.observeAll().first().firstOrNull()
            ?: error("Create an account before importing a transaction.")
        val userCurrency = prefs.prefs.first().currency
        val rates = if (item.currencyCode == userCurrency) null else currency.getRates(item.currencyCode).getOrThrow().rates
        val converted = ImportedAmountConverter.toUserCurrency(item.amount, item.currencyCode, userCurrency, rates)
        val ready = converted as? ImportedAmount.Ready
            ?: error("Could not safely convert ${item.currencyCode} to $userCurrency. Suggestion remains pending.")
        val note = if (ready.note != null) "${item.description} (${ready.note})" else item.description
        val transaction = Transaction(
            accountId = account.id,
            type = item.type,
            amount = ready.amount,
            category = item.category,
            note = note,
            timestamp = item.timestamp,
            source = TxSource.NOTIFICATION,
            externalId = "notification:${item.id}"
        )
        val transactionId = transactions.importFromNotification(transaction)
            ?: error("This notification was already imported.")
        dao.delete(id)
        AppLog.i(AppLog.DB, "notification transaction imported")
        transactionId
    }

    private fun PendingTransactionEntity.toDomain() = PendingTransaction(
        id, packageName, appName, type, amount, currencyCode, category, description, timestamp
    )

    private fun PendingTransaction.toEntity() = PendingTransactionEntity(
        id, packageName, appName, type, amount, currencyCode, category, description, timestamp
    )
}
