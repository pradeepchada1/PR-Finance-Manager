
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

        fun scheduleMonthly(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            firstTriggerAtMillis: Long,
            offsetDays: Int
        ) {
            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            // Recover the original SIP due day from this reminder date.
            val dueCalendar = Calendar.getInstance().apply {
                timeInMillis = firstTriggerAtMillis
                add(Calendar.DAY_OF_MONTH, -offsetDays)
            }

            val triggerCalendar = Calendar.getInstance().apply {
                timeInMillis = firstTriggerAtMillis
            }

            prefs.edit()
                .putLong("${notificationId}_time", firstTriggerAtMillis)
                .putString("${notificationId}_title", title)
                .putString("${notificationId}_message", message)
                .putInt(
                    "${notificationId}_due_day",
                    dueCalendar.get(Calendar.DAY_OF_MONTH)
                )
                .putInt("${notificationId}_offset", offsetDays)
                .putInt(
                    "${notificationId}_hour",
                    triggerCalendar.get(Calendar.HOUR_OF_DAY)
                )
                .putInt(
                    "${notificationId}_minute",
                    triggerCalendar.get(Calendar.MINUTE)
                )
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
                "${notificationId}_title",
                "One Fin SIP Reminder"
            ) ?: "One Fin SIP Reminder"

            val message = prefs.getString(
                "${notificationId}_message",
                "Your SIP payment is due."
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
                .remove("${notificationId}_due_day")
                .remove("${notificationId}_offset")
                .remove("${notificationId}_hour")
                .remove("${notificationId}_minute")
                .apply()
        }

        private fun nextMonthlyTime(
            dueDay: Int,
            offsetDays: Int,
            hour: Int,
            minute: Int,
            afterMillis: Long
        ): Long {
            val calendar = Calendar.getInstance().apply {
                timeInMillis = afterMillis
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            while (true) {
                val candidate = Calendar.getInstance().apply {
                    timeInMillis = calendar.timeInMillis

                    val lastDay = getActualMaximum(Calendar.DAY_OF_MONTH)

                    set(
                        Calendar.DAY_OF_MONTH,
                        dueDay.coerceIn(1, lastDay)
                    )
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)

                    add(Calendar.DAY_OF_MONTH, offsetDays)
                }

                if (candidate.timeInMillis > afterMillis) {
                    return candidate.timeInMillis
                }

                calendar.add(Calendar.MONTH, 1)
            }
        }

        fun restoreMonthlyAlarms(context: Context) {
            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            for ((key, value) in prefs.all) {
                if (!key.endsWith("_time") || value !is Long) continue

                val id = key.removeSuffix("_time").toIntOrNull() ?: continue

                val title = prefs.getString(
                    "${id}_title",
                    "One Fin SIP Reminder"
                ) ?: "One Fin SIP Reminder"

                val message = prefs.getString(
                    "${id}_message",
                    "Your SIP payment is due."
                ) ?: "Your SIP payment is due."

                val dueDay = prefs.getInt(
                    "${id}_due_day",
                    Calendar.getInstance().apply {
                        timeInMillis = value
                    }.get(Calendar.DAY_OF_MONTH)
                )

                val offsetDays = prefs.getInt("${id}_offset", 0)
                val hour = prefs.getInt("${id}_hour", 9)
                val minute = prefs.getInt("${id}_minute", 0)

                val scheduledTime =
                    if (value > System.currentTimeMillis()) {
                        value
                    } else {
                        nextMonthlyTime(
                            dueDay,
                            offsetDays,
                            hour,
                            minute,
                            System.currentTimeMillis()
                        )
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

        if (isMonthly) {
            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            val dueDay = prefs.getInt(
                "${id}_due_day",
                Calendar.getInstance().apply {
                    timeInMillis = intent.getLongExtra(
                        "trigger_at",
                        System.currentTimeMillis()
                    )
                }.get(Calendar.DAY_OF_MONTH)
            )

            val offsetDays = prefs.getInt("${id}_offset", 0)
            val hour = prefs.getInt("${id}_hour", 9)
            val minute = prefs.getInt("${id}_minute", 0)

            val nextTime = nextMonthlyTime(
                dueDay,
                offsetDays,
                hour,
                minute,
                System.currentTimeMillis()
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
