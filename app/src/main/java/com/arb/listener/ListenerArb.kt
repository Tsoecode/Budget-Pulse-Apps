package com.arb.listener

import android.content.Context
import com.arb.listener.data.CapturedLogEntity
import com.arb.listener.data.InstalledAppsRepository
import com.arb.listener.data.ListenerArbDatabase
import com.arb.listener.data.MonitoredAppRepository
import com.arb.listener.service.ArbKeepAliveService
import com.arb.listener.service.ListenerStatusTracker
import com.arb.listener.worker.ListenerWatchdogScheduler

/** ARB = automatic read budget
 * Entry point tunggal untuk modul ListenerARB.
 * Panggil ListenerArb.init(context, callback) di dalam Application.onCreate() aplikasi Anda.
 */
object ListenerArb {

    @Volatile
    private var initialized = false

    lateinit var database: ListenerArbDatabase
        private set

    lateinit var monitoredAppRepository: MonitoredAppRepository
        private set

    lateinit var installedAppsRepository: InstalledAppsRepository
        private set

    lateinit var watchdogScheduler: ListenerWatchdogScheduler
        private set

    @Volatile
    var captureCallback: ListenerArbCallback? = null
        private set

    @Volatile
    var config: ListenerArbConfig = ListenerArbConfig()
        private set

    fun init(
        context: Context,
        callback: ListenerArbCallback? = null,
        config: ListenerArbConfig = ListenerArbConfig()
    ) {
        val appContext = context.applicationContext
        this.captureCallback = callback
        this.config = config

        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    database = ListenerArbDatabase.create(appContext)
                    monitoredAppRepository = MonitoredAppRepository(database.monitoredAppDao())
                    installedAppsRepository = InstalledAppsRepository(appContext)
                    watchdogScheduler = ListenerWatchdogScheduler(appContext)
                    initialized = true
                }
            }
        }

        watchdogScheduler.ensurePeriodicWatchdogScheduled()
        if (ListenerStatusTracker.isNotificationAccessEnabled(appContext) &&
            !ListenerStatusTracker.isConnected.value
        ) {
            ListenerStatusTracker.requestRebindListener(appContext)
        }
    }

    fun isInitialized(): Boolean = initialized

    fun updateCallback(callback: ListenerArbCallback?) {
        this.captureCallback = callback
    }
}

data class ListenerArbConfig(
    /** Aktifkan Foreground Service agar listener tidak mudah dimatikan OEM (Xiaomi/Oppo/Vivo/Samsung). */
    val enableKeepAliveService: Boolean = true,
    /** Jendela deduplikasi notifikasi identik (default 90 detik). */
    val dedupWindowMillis: Long = 90_000L,
    /** Kata kunci sensitif yang otomatis dilewati (OTP/PIN/Password). Kosongkan jika tidak ingin menyaring. */
    val sensitiveKeywords: List<String> = listOf(
        "otp",
        "otp code",
        "kode otp",
        "kode verifikasi",
        "kode rahasia",
        "verification code",
        "security code",
        "one-time password",
        "pin number",
        "pin code",
        "pin verification",
        "password",
        "token",
        "passcode",
        "pass phrase",
        "access code",
        "persetujuan",
        "approval",
        "gagal",
        "failed"
    )
)

/**
 * Kontrak integrasi untuk menyambungkan hasil tangkapan notifikasi bank ke parser
 * pemasukan/pengeluaran milik aplikasi host.
 */
fun interface ListenerArbCallback {
    suspend fun onNotificationCaptured(event: CapturedLogEntity)
}
