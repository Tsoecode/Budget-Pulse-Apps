package com.arb.listener.service

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.SharedPreferences
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ListenerStatusTracker {

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    var lastDisconnectedAtMillis: Long? = null
        private set

    fun setConnected(connected: Boolean, nowMillis: Long = System.currentTimeMillis()) {
        val wasConnected = _isConnected.value
        _isConnected.value = connected
        if (!connected && (wasConnected || lastDisconnectedAtMillis == null)) {
            lastDisconnectedAtMillis = nowMillis
        }
    }

    fun consumeDisconnectWindowStart(): Long? {
        val value = lastDisconnectedAtMillis
        lastDisconnectedAtMillis = null
        return value
    }

    fun isNotificationAccessEnabled(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabledPackages.contains(context.packageName)
    }

    fun isServiceBound(context: Context): Boolean {
        if (!isNotificationAccessEnabled(context)) return false
        return _isConnected.value
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun shouldPromptBatteryExemption(context: Context): Boolean {
        if (isIgnoringBatteryOptimizations(context)) return false
        val prefs = context.getSharedPreferences("automatic_scanner", Context.MODE_PRIVATE)
        return !prefs.getBoolean("battery_exemption_prompted", false)
    }

    fun markBatteryExemptionPrompted(context: Context) {
        context.getSharedPreferences("automatic_scanner", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("battery_exemption_prompted", true)
            .apply()
    }

    fun resetBatteryExemptionPrompt(context: Context) {
        if (isIgnoringBatteryOptimizations(context)) {
            context.getSharedPreferences("automatic_scanner", Context.MODE_PRIVATE)
                .edit()
                .remove("battery_exemption_prompted")
                .apply()
        }
    }

    fun requestRebindListener(context: Context): Boolean {
        return runCatching {
            val component = ComponentName(context.applicationContext, ArbNotificationListenerService::class.java)
            NotificationListenerService.requestRebind(component)
            true
        }.getOrDefault(false)
    }

    /**
     * Memaksa sistem (khususnya Xiaomi/HyperOS, Oppo/ColorOS, Vivo) melakukan re-bind
     * dengan memberi jeda 350ms antar perubahan state agar PackageManager tidak menggabungkannya.
     */
    suspend fun forceRebindListenerAsync(context: Context): Boolean {
        return runCatching {
            val appContext = context.applicationContext
            val component = ComponentName(appContext, ArbNotificationListenerService::class.java)
            val pm = appContext.packageManager
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            delay(350L)
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            delay(350L)
            NotificationListenerService.requestRebind(component)
            true
        }.getOrDefault(false)
    }
}
