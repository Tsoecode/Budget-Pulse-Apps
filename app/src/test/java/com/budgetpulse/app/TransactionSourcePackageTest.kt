package com.budgetpulse.app

import com.budgetpulse.app.domain.model.Transaction
import com.budgetpulse.app.domain.model.TxSource
import com.budgetpulse.app.domain.model.TxType
import com.budgetpulse.app.domain.model.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionSourcePackageTest {
    private fun transaction(source: TxSource, externalId: String?, sourcePackage: String? = null) =
        Transaction(
            accountId = 1,
            type = TxType.EXPENSE,
            amount = 37_000.0,
            category = Category.FOOD,
            note = "test",
            timestamp = 1L,
            source = source,
            externalId = externalId,
            sourcePackage = sourcePackage
        )

    @Test
    fun `notification external id recovers missing package`() {
        assertEquals(
            "com.bca.mybca.omni.android",
            transaction(
                TxSource.NOTIFICATION,
                "notification:com.bca.mybca.omni.android:c2ed4ec0b936"
            ).resolvedSourcePackage()
        )
    }

    @Test
    fun `explicit package takes precedence over external id`() {
        assertEquals(
            "com.bcadigital.blu",
            transaction(
                TxSource.NOTIFICATION,
                "notification:com.bca.mybca.omni.android:opaque",
                "com.bcadigital.blu"
            ).resolvedSourcePackage()
        )
    }

    @Test
    fun `non notification ids are not parsed as package names`() {
        assertNull(transaction(TxSource.MANUAL, "notification:com.bca.app:opaque").resolvedSourcePackage())
    }
}
