
package com.prfinance.manager

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

class PaymentNotificationReceiver : BroadcastReceiver() {

    companion object {
        private const val CHANNEL_ID = "one_fin_payments"
        private const val PREFS = "one_fin_monthly_reminders"

        private fun createPendingIntent(
            context: Context,
            id: Int,
            title: String,
            message: String,
            triggerAtMillis: Long,
            monthly: Boolean
        ): PendingIntent {
            val intent = Intent(
                context,
                PaymentNotificationReceiver::class.java
            ).apply {
                putExtra("notification_id", id)
                putExtra("title", title)
                putExtra("message", message)
                putExtra("monthly", monthly)
                putExtra("trigger_at", triggerAtMillis)
            }

            return PendingIntent.getBroadcast(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun setAlarm(
            context: Context,
            id: Int,
            title: String,
            message: String,
            time: Long,
            monthly: Boolean
        ) {
            if (time <= System.currentTimeMillis()) return

            val alarmManager =
                context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

            val pendingIntent = createPendingIntent(
                context, id, title, message, time, monthly
            )

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                time,
                pendingIntent
            )
        }

        // Existing one-time EMI, card and bill reminders.
        fun schedule(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            triggerAtMillis: Long
        ) {
            setAlarm(
                context,
                notificationId,
                title,
                message,
                triggerAtMillis,
                false
            )
        }

        // Schedule a recurring monthly SIP reminder.
        fun scheduleMonthly(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            firstTriggerAtMillis: Long
        ) {
            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .putLong("${notificationId}_time", firstTriggerAtMillis)
                .putString("${notificationId}_title", title)
                .putString("${notificationId}_message", message)
                .apply()

            setAlarm(
                context,
                notificationId,
                title,
                message,
                firstTriggerAtMillis,
                true
            )
        }

        // Cancel a recurring SIP reminder.
        fun cancelMonthly(
            context: Context,
            notificationId: Int
        ) {
            val alarmManager =
                context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            val title = prefs.getString(
                "${notificationId}_title", "One Fin SIP Reminder"
            ) ?: "One Fin SIP Reminder"

            val message = prefs.getString(
                "${notificationId}_message", "Your SIP payment is due."
            ) ?: "Your SIP payment is due."

            val pendingIntent = createPendingIntent(
                context,
                notificationId,
                title,
                message,
                0L,
                true
            )

            alarmManager.cancel(pendingIntent)

            prefs.edit()
                .remove("${notificationId}_time")
                .remove("${notificationId}_title")
                .remove("${notificationId}_message")
                .apply()
        }

        // Calculate the next monthly occurrence.
        private fun nextFutureMonthlyTime(previousTime: Long): Long {
            val calendar = Calendar.getInstance().apply {
                timeInMillis = previousTime
            }

            do {
                calendar.add(Calendar.MONTH, 1)
            } while (calendar.timeInMillis <= System.currentTimeMillis())

            return calendar.timeInMillis
        }

        // Restore monthly SIP reminders after phone restart.
        fun restoreMonthlyAlarms(context: Context) {
            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            for ((key, value) in prefs.all) {
                if (!key.endsWith("_time") || value !is Long) continue

                val id = key.removeSuffix("_time").toIntOrNull() ?: continue

                val title = prefs.getString(
                    "${id}_title", "One Fin SIP Reminder"
                ) ?: "One Fin SIP Reminder"

                val message = prefs.getString(
                    "${id}_message", "Your SIP payment is due."
                ) ?: "Your SIP payment is due."

                val scheduledTime =
                    if (value > System.currentTimeMillis()) {
                        value
                    } else {
                        nextFutureMonthlyTime(value)
                    }

                prefs.edit()
                    .putLong(key, scheduledTime)
                    .apply()

                setAlarm(
                    context,
                    id,
                    title,
                    message,
                    scheduledTime,
                    true
                )
            }
        }

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Payment Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description =
                        "One Fin EMI, insurance and SIP reminders"
                }

                val manager = context.getSystemService(
                    Context.NOTIFICATION_SERVICE
                ) as NotificationManager

                manager.createNotificationChannel(channel)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        createChannel(context)

        val id = intent.getIntExtra("notification_id", 1001)
        val title = intent.getStringExtra("title")
            ?: "One Fin Reminder"

        val message = intent.getStringExtra("message")
            ?: "Payment is due."

        val isMonthly = intent.getBooleanExtra("monthly", false)

        val notification = NotificationCompat.Builder(
            context,
            CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(message)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Notification permission has not been granted.
        }

        // Schedule the next monthly occurrence after notification fires.
        if (isMonthly) {
            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            val nextTime = nextFutureMonthlyTime(
                intent.getLongExtra(
                    "trigger_at",
                    System.currentTimeMillis()
                )
            )

            prefs.edit()
                .putLong("${id}_time", nextTime)
                .apply()

            val nextIntent = createPendingIntent(
                context,
                id,
                title,
                message,
                nextTime,
                true
            )

            val alarmManager =
                context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextTime,
                nextIntent
            )
        }
    }
}
