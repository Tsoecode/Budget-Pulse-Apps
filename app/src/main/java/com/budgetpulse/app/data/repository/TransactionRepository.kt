package com.budgetpulse.app.data.repository

import com.budgetpulse.app.data.local.TransactionDao
import com.budgetpulse.app.data.local.toDomain
import com.budgetpulse.app.data.local.toEntity
import com.budgetpulse.app.domain.model.Transaction
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TransactionRepository(private val dao: TransactionDao, private val notifications: NotificationRepository) {

    fun observeAll(): Flow<List<Transaction>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observe(id: Long): Flow<Transaction?> = dao.observeById(id).map { it?.toDomain() }

    fun observeForAccount(accountId: Long): Flow<List<Transaction>> =
        dao.observeByAccountId(accountId).map { rows -> rows.map { it.toDomain() } }

    suspend fun get(id: Long): Transaction? = dao.getById(id)?.toDomain()

    suspend fun add(tx: Transaction): Long {
        val id = dao.insert(tx.toEntity())
        AppLog.d(AppLog.DB, "Transaction inserted (id=$id)")
        if (id != -1L) notifications.recordTransaction(tx, id)
        return id
    }

    suspend fun update(tx: Transaction) {
        dao.update(tx.toEntity())
        AppLog.d(AppLog.DB, "Transaction updated")
    }

    suspend fun delete(id: Long) {
        dao.deleteById(id)
        AppLog.d(AppLog.DB, "Transaction deleted")
    }

    suspend fun importFromNotification(tx: Transaction): Long? {
        val id = dao.insert(tx.toEntity())
        if (id == -1L) return null
        notifications.recordTransaction(tx, id)
        return id
    }

    suspend fun deleteAll() {
        dao.deleteAll()
        AppLog.d(AppLog.DB, "DELETE all transactions")
    }
}
