package com.arb.listener.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.arb.listener.ListenerArb

class ArbBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        if (!ListenerArb.isInitialized()) {
            ListenerArb.init(context.applicationContext)
        } else {
            if (ListenerArb.config.enableKeepAliveService) {
                ArbKeepAliveService.start(context.applicationContext)
            }
            if (ListenerStatusTracker.isNotificationAccessEnabled(context)) {
                ListenerStatusTracker.requestRebindListener(context)
            }
            ListenerArb.watchdogScheduler.ensurePeriodicWatchdogScheduled()
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON"
        )
    }
}
