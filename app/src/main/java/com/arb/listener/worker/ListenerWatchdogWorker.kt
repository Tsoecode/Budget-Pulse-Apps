package com.arb.listener.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arb.listener.ListenerArb
import com.arb.listener.service.ArbKeepAliveService
import com.arb.listener.service.ListenerStatusTracker
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/**
 * Jaring pengaman WorkManager tiap 15 menit:
 * 1) Menghidupkan kembali ArbKeepAliveService bila dimatikan sistem.
 * 2) Melakukan soft rebind lalu eskalasi ke forceRebindListenerAsync jika listener terputus.
 */
class ListenerWatchdogWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!ListenerArb.isInitialized()) {
            ListenerArb.init(applicationContext)
        }

        if (ListenerArb.config.enableKeepAliveService && !ArbKeepAliveService.isRunning.value) {
            ArbKeepAliveService.start(applicationContext)
        }

        if (ListenerStatusTracker.isNotificationAccessEnabled(applicationContext) &&
            !ListenerStatusTracker.isConnected.value
        ) {
            ListenerStatusTracker.requestRebindListener(applicationContext)
            delay(4_000L)
            if (!ListenerStatusTracker.isConnected.value) {
                ListenerStatusTracker.forceRebindListenerAsync(applicationContext)
            }
        }

        return Result.success()
    }
}

class ListenerWatchdogScheduler(context: Context) {

    private val workManager = WorkManager.getInstance(context.applicationContext)

    fun ensurePeriodicWatchdogScheduled() {
        val request = PeriodicWorkRequestBuilder<ListenerWatchdogWorker>(
            15,
            TimeUnit.MINUTES
        )
            .addTag(WORK_TAG)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    companion object {
        const val UNIQUE_WORK_NAME = "arb_listener_watchdog_periodic"
        const val WORK_TAG = "arb_listener_watchdog"
    }
}
