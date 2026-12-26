package com.budgetpulse.app.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.budgetpulse.app.BudgetPulseApp
import com.budgetpulse.app.domain.logic.NotificationTransactionParser
import com.budgetpulse.app.domain.model.PendingTransaction
import kotlinx.coroutines.launch

class BankNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val pm = packageManager
        val appName = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }
            .getOrDefault(sbn.packageName)
        val parsed = NotificationTransactionParser.parse(sbn.packageName, appName, title, text) ?: return
        val currency = parsed.currencyCode ?: return
        val item = PendingTransaction(
            id = "${sbn.packageName}:${sbn.key}",
            packageName = sbn.packageName,
            appName = appName,
            type = parsed.type,
            amount = parsed.amount,
            currencyCode = currency,
            category = parsed.category,
            description = parsed.description,
            timestamp = sbn.postTime
        )
        (application as? BudgetPulseApp)?.container?.let { container ->
            container.applicationScope.launch { container.pendingTransactionRepository.suggest(item) }
        }
    }
}
