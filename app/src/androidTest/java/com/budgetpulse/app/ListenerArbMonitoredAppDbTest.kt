package com.budgetpulse.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.arb.listener.data.ListenerArbDatabase
import com.arb.listener.data.MonitoredAppRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListenerArbMonitoredAppDbTest {
    private lateinit var db: ListenerArbDatabase
    private lateinit var repository: MonitoredAppRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ListenerArbDatabase::class.java
        ).allowMainThreadQueries().build()
        repository = MonitoredAppRepository(db.monitoredAppDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun packagesAreDisabledUntilUserSelectsTheirExactPackage() = runBlocking {
        assertFalse(repository.isPackageMonitored("com.bca.mybca.omni.android"))
        repository.setMonitored("com.bca.mybca.omni.android", "myBCA", true)
        assertTrue(repository.isPackageMonitored("com.bca.mybca.omni.android"))
        assertFalse(repository.isPackageMonitored("com.bca.mybca.omni.android.fake"))
        assertFalse(repository.isPackageMonitored("com.whatsapp"))
        repository.setMonitored("com.bca.mybca.omni.android", "myBCA", false)
        assertFalse(repository.isPackageMonitored("com.bca.mybca.omni.android"))
    }
}
