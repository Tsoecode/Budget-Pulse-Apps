package com.budgetpulse.app

import com.budgetpulse.app.domain.logic.SyncInterval
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncIntervalTest {
    @Test
    fun knownIntervalsArePreserved() {
        assertEquals(SyncInterval.TEN_MINUTES, SyncInterval.fromMinutes(10))
        assertEquals(SyncInterval.ONE_HOUR, SyncInterval.fromMinutes(60))
        assertEquals(SyncInterval.ONE_DAY, SyncInterval.fromMinutes(1440))
    }

    @Test
    fun unsupportedValuesFallBackToSafeDefault() {
        assertEquals(SyncInterval.DEFAULT, SyncInterval.fromMinutes(1))
        assertEquals(SyncInterval.DEFAULT, SyncInterval.fromMinutes(15))
        assertEquals(SyncInterval.DEFAULT, SyncInterval.fromMinutes(-10))
    }
}
