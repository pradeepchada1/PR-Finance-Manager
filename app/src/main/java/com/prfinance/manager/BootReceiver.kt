package com.prfinance.manager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            PaymentNotificationReceiver.restoreOneTimeAlarms(context)
            PaymentNotificationReceiver.restoreBirthdayAlarms(context)
            PaymentNotificationReceiver.restoreMonthlyAlarms(context)
            PaymentNotificationReceiver.restoreLoanEmiAlarms(context)
            PaymentNotificationReceiver.restoreLoanAdvanceAlarms(context)

            // Restore Bill Auto-Payment alarms
            PaymentNotificationReceiver.restoreBillAutoPaymentAlarms(context)
        }
    }
}
