package com.arb.listener.service

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.os.IBinder
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.arb.listener.ListenerArb
import com.arb.listener.data.CapturedLogEntity
import com.arb.listener.extractor.NotificationExtractor
import com.arb.listener.extractor.NotificationFilter
import com.arb.listener.extractor.RecentHashCache
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * NotificationListenerService inti dari ListenerARB.
 * - Menggunakan exact packageName terhadap tabel monitored_apps (anti salah deteksi aplikasi).
 * - Memulihkan notifikasi aktif yang sempat terlewat saat terputus begitu onListenerConnected terpanggil.
 * - Menyimpan log lokal & memanggil ListenerArb.captureCallback agar parser milik host bisa langsung memproses.
 */
class ArbNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentHashCache = RecentHashCache(maxSize = 512)

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == SERVICE_INTERFACE) {
            ListenerStatusTracker.setConnected(true)
        }
        return super.onBind(intent)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val disconnectStartedAt = ListenerStatusTracker.consumeDisconnectWindowStart()
        ListenerStatusTracker.setConnected(true)

        if (!ListenerArb.isInitialized()) {
            ListenerArb.init(applicationContext)
        }

        if (disconnectStartedAt != null) {
            serviceScope.launch {
                recoverMissedActiveNotifications(sinceMillis = disconnectStartedAt - CATCHUP_GRACE_MS)
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ListenerStatusTracker.setConnected(false)
        runCatching {
            requestRebind(ComponentName(this, ArbNotificationListenerService::class.java))
        }
        if (ListenerArb.isInitialized() && ListenerArb.config.enableKeepAliveService) {
            ArbKeepAliveService.start(applicationContext)
        }
    }

    override fun onDestroy() {
        ListenerStatusTracker.setConnected(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        ListenerStatusTracker.setConnected(true)
        processStatusBarNotification(sbn)
    }

    private fun recoverMissedActiveNotifications(sinceMillis: Long) {
        val activeList = runCatching { activeNotifications }.getOrNull() ?: return
        for (sbn in activeList) {
            if (sbn != null && sbn.postTime >= sinceMillis) {
                processStatusBarNotification(sbn)
            }
        }
    }

    private fun processStatusBarNotification(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val notification = sbn.notification ?: return
        val sourcePackage = sbn.packageName ?: return
        val flags = notification.flags

        // 1) Filter metadata agar tidak salah baca ongoing/group summary/notif milik sendiri.
        val ignoreMeta = NotificationFilter.shouldIgnoreByMetadata(
            sourcePackage = sourcePackage,
            ownPackageName = packageName,
            isOngoing = sbn.isOngoing || (flags and Notification.FLAG_ONGOING_EVENT) != 0,
            isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            isForegroundService = (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        )
        if (ignoreMeta) return

        if (!ListenerArb.isInitialized()) {
            ListenerArb.init(applicationContext)
        }

        val postTime = if (sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis()

        serviceScope.launch {
            // 2) Cocokkan EXACT packageName terhadap daftar aplikasi bank yang dipilih pengguna.
            val monitoredApp = ListenerArb.monitoredAppRepository.getByPackage(sourcePackage)
            if (monitoredApp == null || !monitoredApp.enabled) return@launch

            val appLabel = resolveAppLabel(sourcePackage, monitoredApp.appLabel)
            val extracted = NotificationExtractor.extract(
                packageName = sourcePackage,
                notification = notification,
                postTime = postTime,
                fallbackAppLabel = appLabel
            ) ?: return@launch

            if (NotificationFilter.isSummaryText(extracted.body)) return@launch

            val config = ListenerArb.config
            if (NotificationFilter.containsSensitiveKeyword(
                    title = extracted.title,
                    body = extracted.body,
                    keywords = config.sensitiveKeywords
                )
            ) {
                return@launch
            }

            // 3) Deduplikasi 2 lapis (in-memory LRU cache + database Room)
            val dedupHash = NotificationFilter.computeDedupHash(
                packageName = extracted.packageName,
                title = extracted.title,
                body = extracted.body
            )
            val nowMillis = System.currentTimeMillis()
            val windowMillis = config.dedupWindowMillis.coerceAtLeast(1_000L)

            if (recentHashCache.isDuplicateOrAdd(dedupHash, nowMillis, windowMillis)) return@launch
            val logDao = ListenerArb.database.capturedLogDao()
            if (logDao.countRecentHash(dedupHash, nowMillis - windowMillis) > 0) return@launch

            // 4) Simpan ke log lokal
            val entity = CapturedLogEntity(
                packageName = extracted.packageName,
                appLabel = appLabel,
                title = extracted.title,
                body = extracted.body,
                postTime = extracted.postTime,
                capturedAt = nowMillis,
                dedupHash = dedupHash,
                processedByHost = false
            )
            val insertedId = logDao.insertIgnore(entity)
            if (insertedId <= 0L) return@launch

            // 5) Teruskan ke parser pemasukan/pengeluaran milik aplikasi host
            val savedEvent = entity.copy(id = insertedId)
            val callback = ListenerArb.captureCallback
            if (callback == null) {
                AppLog.w(AppLog.STATE, "Captured notification has no host callback; keeping it for retry")
                return@launch
            }
            runCatching { callback.onNotificationCaptured(savedEvent) }
                .onSuccess { logDao.markProcessed(insertedId) }
                .onFailure {
                    AppLog.e(AppLog.STATE, "Captured notification handoff failed; keeping it for retry", it)
                    serviceScope.launch {
                        kotlinx.coroutines.delay(2_000L)
                        val retry = logDao.getUnprocessed().firstOrNull { row -> row.id == insertedId } ?: return@launch
                        runCatching { callback.onNotificationCaptured(retry) }
                            .onSuccess { logDao.markProcessed(insertedId) }
                            .onFailure { AppLog.e(AppLog.STATE, "Captured notification retry failed; will retry on app start", it) }
                    }
                }
        }
    }

    private fun resolveAppLabel(pkgName: String, fallbackLabel: String): String {
        val resolved = runCatching {
            val appInfo = packageManager.getApplicationInfo(pkgName, 0)
            packageManager.getApplicationLabel(appInfo)?.toString()?.trim().orEmpty()
        }.getOrDefault("")
        return resolved.ifBlank { fallbackLabel.ifBlank { pkgName } }
    }

    companion object {
        private const val CATCHUP_GRACE_MS = 5_000L
    }
}
