package com.arb.listener.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground Service ringan (specialUse) dengan Watchdog 24/7 yang otomatis
 * menyambungkan ulang ArbNotificationListenerService bila diputus sistem/OEM.
 */
class ArbKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchdogJob: Job? = null
    private val reconnectPolicy = ListenerReconnectPolicy()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        val notification = buildNotification()
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        val started = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
            true
        }.getOrDefault(false)

        if (!started) {
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        ensureWatchdogStarted()
        return START_STICKY
    }

    override fun onDestroy() {
        watchdogJob?.cancel()
        watchdogJob = null
        serviceScope.cancel()
        _isRunning.value = false
        super.onDestroy()
    }

    private fun ensureWatchdogStarted() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = serviceScope.launch {
            while (currentCoroutineContext().isActive) {
                val accessEnabled = ListenerStatusTracker.isNotificationAccessEnabled(applicationContext)
                val isConnected = ListenerStatusTracker.isConnected.value
                when (reconnectPolicy.evaluate(System.currentTimeMillis(), accessEnabled, isConnected)) {
                    WatchdogAction.SOFT_REBIND -> {
                        ListenerStatusTracker.requestRebindListener(applicationContext)
                    }
                    WatchdogAction.FORCE_REBIND -> {
                        ListenerStatusTracker.forceRebindListenerAsync(applicationContext)
                    }
                    WatchdogAction.NONE -> Unit
                }
                delay(WATCHDOG_INTERVAL_MS)
            }
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Notification listener",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps the bank notification listener available in the background."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        // Ganti smallIcon dengan icon aplikasi Anda sendiri (mis. R.drawable.ic_stat_listener).
        val smallIconRes = applicationInfo.icon
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(smallIconRes)
            .setContentTitle("Notification listener active")
            .setContentText("Waiting for notifications from selected banking apps.")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "arb_listener_keep_alive"
        private const val NOTIFICATION_ID = 2001
        private const val WATCHDOG_INTERVAL_MS = 10_000L
        private const val ACTION_START = "com.arb.listener.action.START"
        private const val ACTION_STOP = "com.arb.listener.action.STOP"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context): Boolean {
            val intent = Intent(context.applicationContext, ArbKeepAliveService::class.java).apply {
                action = ACTION_START
            }
            return runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, ArbKeepAliveService::class.java)
                )
            }
            _isRunning.value = false
        }
    }
}
