package com.budgetpulse.app

import com.arb.listener.data.CapturedLogEntity
import com.budgetpulse.app.domain.logic.ListenerArbPendingHandoff
import com.budgetpulse.app.domain.model.PendingTransaction
import com.budgetpulse.app.domain.model.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationTransactionParserTest {
    @Test
    fun parsesBluIncomingTransferIntoPendingSuggestion() = runBlocking {
        var pending: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(saveTransaction = { pending = it })
        handoff.onCaptured(
            CapturedLogEntity.create(
                "com.blu.android", "blu", "Kamu Menerima Dana Nih!",
                "Hore! Ada dana masuk Rp 15.000 dari I KETUT SUARDANA", 123L, 456L
            )
        )
        assertEquals("IDR", pending?.currencyCode)
        assertEquals(15_000.0, pending?.amount ?: 0.0, 0.001)
        assertEquals(TxType.INCOME, pending?.type)
        assertEquals("com.blu.android", pending?.packageName)
    }

    @Test
    fun parsesMyBcaExpenseIntoPendingSuggestion() = runBlocking {
        var pending: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(saveTransaction = { pending = it })
        handoff.onCaptured(
            CapturedLogEntity.create(
                "id.co.bca.mybca", "myBCA", "Catatan Finansial",
                "Pengeluaran sebesar IDR 15,000.00 di kategori Transfer Rekening.", 123L, 456L
            )
        )
        assertEquals("IDR", pending?.currencyCode)
        assertEquals(15_000.0, pending?.amount ?: 0.0, 0.001)
        assertEquals(TxType.EXPENSE, pending?.type)
    }

    @Test
    fun parsesSeaBankIncomingTransferNotification() = runBlocking {
        val direct = com.budgetpulse.app.domain.logic.TransactionTextParser.parse(
            "Transfer Masuk",
            "Kamu menerima transfer saldo senilai Rp10.000 ke rekening 4622. Ref. number 20261227BBLUIDJA010O0257966958."
        )
        assertEquals(TxType.INCOME, direct?.type)
        assertEquals(10_000.0, direct?.amount ?: 0.0, 0.001)
        assertEquals("IDR", direct?.currencyCode)
        var parsed: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(saveTransaction = { parsed = it })
        handoff.onCaptured(
            CapturedLogEntity.create(
                "id.co.bankbkemobile.digitalbank", "SeaBank", "Transfer Masuk",
                "Kamu menerima transfer saldo senilai Rp10.000 ke rekening 4622. Ref. number 20261227BBLUIDJA010O0257966958.",
                123L, 456L
            )
        )
        assertEquals(TxType.INCOME, parsed?.type)
        assertEquals(10_000.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("IDR", parsed?.currencyCode)
    }

    @Test
    fun parsesSeaBankRealtimeTransferDespiteFraudWarningFooter() = runBlocking {
        val parsed = com.budgetpulse.app.domain.logic.TransactionTextParser.parse(
            "Realtime Transfer",
            "Kamu baru melakukan transfer real-time senilai Rp10.000 pada 27 Dec 2026 02:50. Jika kamu tidak melakukan ini, segera hubungi 1500130."
        )
        assertEquals(TxType.EXPENSE, parsed?.type)
        assertEquals(10_000.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("IDR", parsed?.currencyCode)
    }

    @Test
    fun rejectsExplicitlyFailedTransfer() {
        val parsed = com.budgetpulse.app.domain.logic.TransactionTextParser.parse(
            "Transfer Gagal", "Transfer gagal Rp10.000"
        )
        assertNull(parsed)
    }

    @Test
    fun parsesExactCapturedBluOutgoingAlert() {
        val parsed = com.budgetpulse.app.domain.logic.TransactionTextParser.parse(
            "Kamu Berhasil Mengirimkan Dana!", "Transfer Rp 10.000 ke I KETUT SUARDANA berhasil"
        )
        assertEquals(TxType.EXPENSE, parsed?.type)
        assertEquals(10_000.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("IDR", parsed?.currencyCode)
    }

    @Test
    fun parsesExactCapturedBluIncomingAlert() {
        val parsed = com.budgetpulse.app.domain.logic.TransactionTextParser.parse(
            "Kamu Menerima Dana Nih!", "Hore! Ada dana masuk Rp 10.000 dari I KETUT SUARDANA"
        )
        assertEquals(TxType.INCOME, parsed?.type)
        assertEquals(10_000.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("IDR", parsed?.currencyCode)
    }

    @Test
    fun parsesBluSentMoneyNotification() = runBlocking {
        var parsed: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(saveTransaction = { parsed = it })
        handoff.onCaptured(
            CapturedLogEntity.create(
                "com.bcadigital.blu", "blu", "Kamu Berhasil Mengirimkan Dana!",
                "Transfer Rp 10.000 ke I KETUT SUARDANA berhasil", 123L, 456L
            )
        )
        assertEquals(TxType.EXPENSE, parsed?.type)
        assertEquals(10_000.0, parsed?.amount ?: 0.0, 0.001)
        assertEquals("IDR", parsed?.currencyCode)
    }

    @Test
    fun parsesBluSuccessfulQrisTransactionIntoPendingSuggestion() = runBlocking {
        var pending: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(saveTransaction = { pending = it })
        handoff.onCaptured(
            CapturedLogEntity.create(
                "com.blu.android", "blu", "Yes, Transaksi QRIS Berhasil!",
                "Transaksi di MR AYAM GEPREK Rp 10.000 berhasil", 123L, 456L
            )
        )
        assertEquals(TxType.EXPENSE, pending?.type)
        assertEquals(10_000.0, pending?.amount ?: 0.0, 0.001)
        assertEquals("IDR", pending?.currencyCode)
        assertEquals("MR AYAM GEPREK", pending?.description)
    }

    @Test
    fun doesNotSuggestUnsupportedCurrencyOrUnrelatedNotifications() = runBlocking {
        var pending: PendingTransaction? = null
        val handoff = ListenerArbPendingHandoff(saveTransaction = { pending = it })
        handoff.onCaptured(CapturedLogEntity.create("com.blu.android", "blu", "Transfer", "Payment CHF 10.00", 1L, 2L))
        assertNull(pending)
        handoff.onCaptured(CapturedLogEntity.create("com.blu.android", "blu", "Welcome", "Hello", 3L, 4L))
        assertNull(pending)
    }
}
