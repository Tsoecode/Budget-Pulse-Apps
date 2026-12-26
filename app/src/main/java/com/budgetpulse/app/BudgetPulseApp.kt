package com.budgetpulse.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.budgetpulse.app.di.AppContainer
import com.budgetpulse.app.di.DefaultAppContainer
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
        AppLog.i(AppLog.STATE, "BudgetPulse started")
        container.applicationScope.launch {
            container.currencyConversionRepository.reconcilePending().onFailure {
                AppLog.e(AppLog.DB, "pending currency conversion recovery is still required", it)
            }
        }
    }
}
