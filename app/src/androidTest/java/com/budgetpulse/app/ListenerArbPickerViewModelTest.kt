package com.budgetpulse.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.arb.listener.data.InstalledAppInfo
import com.arb.listener.data.InstalledAppsRepository
import com.arb.listener.data.ListenerArbDatabase
import com.arb.listener.data.MonitoredAppRepository
import com.arb.listener.ui.BankAppPickerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListenerArbPickerViewModelTest {
    @Test
    fun selectingAnInstalledAppPersistsOnlyItsExactPackage() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ListenerArbDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val monitored = MonitoredAppRepository(db.monitoredAppDao())
            val installed = InstalledAppsRepository(ApplicationProvider.getApplicationContext())
            val vm = BankAppPickerViewModel(installed, monitored)
            val initial = vm.uiState.first { !it.isLoading }
            assertEquals(initial.items.map { it.packageName }.distinct().size, initial.items.size)
            val app = initial.items.firstOrNull()
            if (app != null) {
                assertFalse(monitored.isPackageMonitored(app.packageName))
                vm.onToggleApp(app, true)
                assertTrue(monitored.isPackageMonitored(app.packageName))
                assertFalse(monitored.isPackageMonitored(app.packageName + ".lookalike"))
                vm.onToggleApp(app, false)
                assertFalse(monitored.isPackageMonitored(app.packageName))
            }
        } finally {
            db.close()
        }
    }
}
