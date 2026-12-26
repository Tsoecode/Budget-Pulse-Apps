package com.budgetpulse.app.domain.logic

import com.arb.listener.data.CapturedLogEntity
import com.budgetpulse.app.data.repository.PendingTransactionRepository
import com.budgetpulse.app.domain.model.PendingTransaction

/** Sends captured ListenerARB records through BudgetPulse's existing suggestion review flow. */
class ListenerArbPendingHandoff(
    private val saveTransaction: suspend (PendingTransaction) -> Unit,
    private val parser: (String, String, String, String) -> com.budgetpulse.app.domain.model.ParsedTransaction? =
        { _, _, title, text -> TransactionTextParser.parse(title, text) }
) {
    constructor(
        repository: PendingTransactionRepository,
        parser: (String, String, String, String) -> com.budgetpulse.app.domain.model.ParsedTransaction? =
            { _, _, title, text -> TransactionTextParser.parse(title, text) }
    ) : this({ item -> repository.importCaptured(item) }, parser)

    suspend fun onCaptured(event: CapturedLogEntity): Boolean {
        val parsed = parser(event.packageName, event.appLabel, event.title, event.body) ?: return false
        val currency = parsed.currencyCode ?: return false
        saveTransaction(
            PendingTransaction(
                id = "${event.packageName}:${event.dedupHash}",
                packageName = event.packageName,
                appName = event.appLabel,
                type = parsed.type,
                amount = parsed.amount,
                currencyCode = currency,
                category = parsed.category,
                description = parsed.description,
                timestamp = event.postTime
            )
        )
        return true
    }
}
