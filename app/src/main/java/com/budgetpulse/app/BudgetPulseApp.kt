package com.budgetpulse.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.budgetpulse.app.di.AppContainer
import com.budgetpulse.app.di.DefaultAppContainer
import com.arb.listener.ListenerArb
import com.arb.listener.ListenerArbCallback
import com.arb.listener.data.CapturedLogEntity
import com.arb.listener.data.InstalledAppsRepository
import com.arb.listener.data.ListenerArbDatabase
import com.arb.listener.ui.BankAppPickerViewModel
import com.budgetpulse.app.domain.logic.ListenerArbPendingHandoff
import com.budgetpulse.app.ui.common.PerfTier
import com.budgetpulse.app.ui.common.Performance
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.launch

class BudgetPulseApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    /** Small image caches (flags, news banners): keeps memory use low on under-spec phones. */
    override fun newImageLoader(): ImageLoader {
        val lite = Performance.tierFor(this) == PerfTier.Lite
        return ImageLoader.Builder(this)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(if (lite) 0.06 else 0.12).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("image_cache")).maxSizeBytes(24L * 1024 * 1024).build() }
            .allowRgb565(true)          // opaque images use half the memory
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
        ListenerArb.init(this, callback = object : ListenerArbCallback {
            private val handoff by lazy { ListenerArbPendingHandoff(container.pendingTransactionRepository) }

            override suspend fun onNotificationCaptured(event: CapturedLogEntity) {
                if (!handoff.onCaptured(event)) error("Notification was not recognized as a transaction")
            }
        })
        AppLog.i(AppLog.STATE, "BudgetPulse started")
        container.applicationScope.launch {
            val capturedDao = ListenerArb.database.capturedLogDao()
            capturedDao.getUnprocessed().forEach { event ->
                runCatching { ListenerArb.captureCallback?.onNotificationCaptured(event) }
                    .onSuccess {
                        if (ListenerArb.captureCallback != null) capturedDao.markProcessed(event.id)
                    }
                    .onFailure { AppLog.e(AppLog.STATE, "Captured notification handoff failed; will retry on next app start", it) }
            }
            // Older app builds marked captures processed even when their parser rejected them. Re-run
            // those rows once; notification external IDs make successful history imports idempotent.
            capturedDao.getRecentProcessed(limit = 100).forEach { event ->
                runCatching { ListenerArb.captureCallback?.onNotificationCaptured(event) }
                    .onFailure { AppLog.e(AppLog.STATE, "Previously processed notification replay failed", it) }
            }
            container.currencyConversionRepository.reconcilePending().onFailure {
                AppLog.e(AppLog.DB, "pending currency conversion recovery is still required", it)
            }
        }
    }
}
