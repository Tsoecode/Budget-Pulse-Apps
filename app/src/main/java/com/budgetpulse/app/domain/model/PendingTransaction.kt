package com.budgetpulse.app.domain.model

data class PendingTransaction(
    val id: String,
    val packageName: String,
    val appName: String,
    val type: TxType,
    val amount: Double,
    val currencyCode: String,
    val category: Category,
    val description: String,
    val timestamp: Long
)
