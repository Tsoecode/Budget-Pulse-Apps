package com.budgetpulse.app

import com.budgetpulse.app.domain.logic.InitialSyncRange
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialSyncRangeTest {
    @Test
    fun historyScanSupportsSevenAndThirtyDaysAndNormalizesUnknownValues() {
        assertEquals(7, InitialSyncRange.fromDays(7).days)
        assertEquals(30, InitialSyncRange.fromDays(30).days)
        assertEquals(InitialSyncRange.fromDays(14), InitialSyncRange.DEFAULT)
        assertEquals(7L * 24 * 60 * 60 * 1000, InitialSyncRange.ONE_WEEK.durationMs)
        assertEquals(30L * 24 * 60 * 60 * 1000, InitialSyncRange.ONE_MONTH.durationMs)
    }
}
