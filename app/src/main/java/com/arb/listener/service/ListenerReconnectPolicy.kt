package com.arb.listener.service

enum class WatchdogAction {
    NONE,
    SOFT_REBIND,
    FORCE_REBIND
}

/**
 * State machine pemulihan otomatis untuk NotificationListenerService:
 * 1) Begitu terputus -> SOFT_REBIND (requestRebind).
 * 2) Jika setelah [softRetryGraceMs] belum tersambung -> FORCE_REBIND (toggle component + requestRebind)
 *    dengan jeda cooldown [forceRebindCooldownMs] agar tidak di-throttle oleh Android.
 */
class ListenerReconnectPolicy(
    private val softRetryGraceMs: Long = 8_000L,
    private val forceRebindCooldownMs: Long = 120_000L
) {
    private var lastSoftRebindMs: Long = 0L
    private var lastForceRebindMs: Long = 0L

    @Synchronized
    fun evaluate(
        nowMs: Long,
        accessEnabled: Boolean,
        isConnected: Boolean
    ): WatchdogAction {
        if (!accessEnabled || isConnected) {
            lastSoftRebindMs = 0L
            lastForceRebindMs = 0L
            return WatchdogAction.NONE
        }

        if (lastSoftRebindMs == 0L) {
            lastSoftRebindMs = nowMs
            return WatchdogAction.SOFT_REBIND
        }

        if (nowMs - lastSoftRebindMs < softRetryGraceMs) {
            return WatchdogAction.NONE
        }

        val canForce = lastForceRebindMs == 0L || (nowMs - lastForceRebindMs >= forceRebindCooldownMs)
        if (canForce) {
            lastForceRebindMs = nowMs
            return WatchdogAction.FORCE_REBIND
        }

        return WatchdogAction.NONE
    }
}
