package com.budgetpulse.app

import com.budgetpulse.app.domain.logic.MonitoredPackageMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoredPackageMatcherTest {
    @Test
    fun acceptsOnlyAnExactEnabledPackage() {
        assertTrue(MonitoredPackageMatcher.isEnabled("com.bca.mybca.omni.android", setOf("com.bca.mybca.omni.android")))
        assertFalse(MonitoredPackageMatcher.isEnabled("com.whatsapp", setOf("com.bca.mybca.omni.android")))
        assertFalse(MonitoredPackageMatcher.isEnabled("com.bca.mybca.omni.android.fake", setOf("com.bca.mybca.omni.android")))
        assertFalse(MonitoredPackageMatcher.isEnabled("com.bca.mybca.omni.android", emptySet()))
    }
}
