package com.arb.listener.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class InstalledAppInfo(
    val packageName: String,
    val appLabel: String
)

/**
 * Mengambil daftar aplikasi terpasang yang memiliki launcher icon.
 * Membutuhkan blok <queries> MAIN/LAUNCHER di AndroidManifest.xml untuk Android 11+ (API 30+).
 */
class InstalledAppsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val iconCache = ConcurrentHashMap<String, Drawable>()

    suspend fun getLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = appContext.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val ownPackage = appContext.packageName
        val uniqueApps = LinkedHashMap<String, InstalledAppInfo>()

        for (info in resolveInfos) {
            val activityInfo = info.activityInfo ?: continue
            val pkgName = activityInfo.packageName ?: continue
            if (pkgName == ownPackage || uniqueApps.containsKey(pkgName)) continue

            val label = runCatching {
                activityInfo.applicationInfo.loadLabel(pm)?.toString()?.trim().orEmpty()
            }.getOrDefault("")
                .ifBlank {
                    runCatching { info.loadLabel(pm)?.toString()?.trim().orEmpty() }.getOrDefault("")
                }
                .ifBlank { pkgName }

            uniqueApps[pkgName] = InstalledAppInfo(
                packageName = pkgName,
                appLabel = label
            )
        }

        uniqueApps.values.sortedBy { it.appLabel.lowercase() }
    }

    suspend fun loadAppIcon(packageName: String): Drawable? {
        iconCache[packageName]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                appContext.packageManager.getApplicationIcon(packageName)
            }.getOrNull()?.also { drawable ->
                iconCache[packageName] = drawable
            }
        }
    }
}
