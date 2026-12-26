package com.budgetpulse.app.domain.logic

import com.budgetpulse.app.domain.model.ParsedTransaction

/** Conservative classifier for Android-posted bank/e-wallet notifications. */
object NotificationTransactionParser {
    fun parse(packageName: String, appName: String, title: String, text: String): ParsedTransaction? {
        if (!TransactionTextParser.isBankApp("$appName $packageName")) return null
        val parsed = TransactionTextParser.parse(title, text.take(4000)) ?: return null
        return parsed.takeIf { it.currencyCode != null }
    }
}
