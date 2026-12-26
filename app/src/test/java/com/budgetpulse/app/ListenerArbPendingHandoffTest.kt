package com.budgetpulse.app

import com.arb.listener.data.CapturedLogEntity
import com.budgetpulse.app.domain.logic.ListenerArbPendingHandoff
import com.budgetpulse.app.domain.model.Category
import com.budgetpulse.app.domain.model.ParsedTransaction
import com.budgetpulse.app.domain.model.PendingTransaction
import com.budgetpulse.app.domain.model.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListenerArbPendingHandoffTest {
    @Test
    fun persistsParsedTransactionDirectlyFromCapture() = runBlocking {
        var inserted: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(
            saveTransaction = { inserted = it },
            parser = { _, _, _, _ -> ParsedTransaction(TxType.EXPENSE, 15_000.0, "IDR", "Transfer Rekening", Category.OTHER_EXPENSE) }
        )
        val event = CapturedLogEntity.create("id.co.bca", "myBCA", "Catatan Finansial", "Pengeluaran IDR 15,000", 123L, 456L)

        handoff.onCaptured(event)

        assertEquals("id.co.bca", inserted?.packageName)
        assertEquals("IDR", inserted?.currencyCode)
        assertEquals(15_000.0, inserted?.amount ?: 0.0, 0.001)
        assertEquals(123L, inserted?.timestamp)
    }

    @Test
    fun ignoresNonTransactionNotifications() = runBlocking {
        var inserted: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(saveTransaction = { inserted = it }) { _, _, _, _ -> null }
        handoff.onCaptured(CapturedLogEntity.create("id.co.bca", "myBCA", "Welcome", "Hello", 1L, 2L))
        assertNull(inserted)
    }
}
