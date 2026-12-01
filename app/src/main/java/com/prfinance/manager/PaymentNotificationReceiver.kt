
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
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

class PaymentNotificationReceiver : BroadcastReceiver() {

    companion object {

        private const val CHANNEL_ID = "fin_uniq_payments"
        private const val PREFS = "fin_uniq_monthly_reminders"
        private const val LOAN_EMI_PREFS = "fin_uniq_loan_emi_events"
        private const val BILL_AUTO_PREFS = "fin_uniq_bill_auto_events"
        private const val ONE_TIME_PREFS = "fin_uniq_one_time_reminders"

        private fun createPendingIntent(
            context: Context,
            id: Int,
            title: String,
            message: String,
            triggerAtMillis: Long,
            monthly: Boolean,
            loanEmi: Boolean = false,
            loanId: String = "",
            loanName: String = "",
            amount: Double = 0.0,
            dueDate: String = "",
            originalDueDay: Int = 0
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
                putExtra("loan_emi", loanEmi)
                putExtra("loan_id", loanId)
                putExtra("loan_name", loanName)
                putExtra("loan_amount", amount)
                putExtra("loan_due_date", dueDate)
                putExtra("loan_original_due_day", originalDueDay)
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
            monthly: Boolean,
            loanEmi: Boolean = false,
            loanId: String = "",
            loanName: String = "",
            amount: Double = 0.0,
            dueDate: String = "",
            originalDueDay: Int = 0
        ) {

            if (time <= System.currentTimeMillis()) return

            val alarmManager =
                context.getSystemService(Context.ALARM_SERVICE)
                    as AlarmManager

            val pendingIntent = createPendingIntent(
                context,
                id,
                title,
                message,
                time,
                monthly,
                loanEmi,
                loanId,
                loanName,
                amount,
                dueDate,
                originalDueDay
            )

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                time,
                pendingIntent
            )
        }

private fun cancelAlarm(
    context: Context,
    notificationId: Int
) {
    val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE)
            as AlarmManager

    val intent = Intent(
        context,
        PaymentNotificationReceiver::class.java
    )

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        notificationId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
    )

    alarmManager.cancel(pendingIntent)
    pendingIntent.cancel()
}

        // Cancel a notification alarm using its existing ID. 
fun cancelNotification(
    context: Context,
    notificationId: Int
) {
    val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE)
            as AlarmManager

    val intent = Intent(
        context,
        PaymentNotificationReceiver::class.java
    )

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        notificationId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
    )

    alarmManager.cancel(pendingIntent)
    pendingIntent.cancel()

    // Remove saved ordinary reminder details.
    val prefs = context.getSharedPreferences(
        ONE_TIME_PREFS,
        Context.MODE_PRIVATE
    )

    prefs.edit()
        .remove("${notificationId}_time")
        .remove("${notificationId}_title")
        .remove("${notificationId}_message")
        .apply()
}
        
// Regular one-time notification with persistent storage.
fun schedule(
    context: Context,
    notificationId: Int,
    title: String,
    message: String,
    triggerAtMillis: Long
) {
    if (triggerAtMillis <= System.currentTimeMillis()) return

    val prefs = context.getSharedPreferences(
        ONE_TIME_PREFS,
        Context.MODE_PRIVATE
    )

    prefs.edit()
        .putString("${notificationId}_title", title)
        .putString("${notificationId}_message", message)
        .putLong("${notificationId}_time", triggerAtMillis)
        .apply()

    setAlarm(
        context,
        notificationId,
        title,
        message,
        triggerAtMillis,
        false
    )
}

        // Schedule automatic EMI event.
        fun scheduleLoanEmi(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            triggerAtMillis: Long,
            loanId: String,
            loanName: String,
            amount: Double,
            dueDate: String,
            originalDueDay: Int
        ) {

            if (triggerAtMillis <= System.currentTimeMillis()) return

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .putString("${notificationId}_loan_id", loanId)
                .putString("${notificationId}_loan_name", loanName)
                .putString("${notificationId}_amount", amount.toString())
                .putString("${notificationId}_due_date", dueDate)
                .putString("${notificationId}_title", title)
                .putString("${notificationId}_message", message)
                .putInt(
                    "${notificationId}_original_due_day",
                    originalDueDay
                )
                .putLong("${notificationId}_time", triggerAtMillis)
                .apply()

            setAlarm(
                context,
                notificationId,
                title,
                message,
                triggerAtMillis,
                false,
                true,
                loanId,
                loanName,
                amount,
                dueDate,
                originalDueDay
            )
        }

        // Schedule persistent 2-day-before EMI reminder.
        fun scheduleLoanAdvanceReminder(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            triggerAtMillis: Long
        ) {

            if (triggerAtMillis <= System.currentTimeMillis()) return

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .putLong(
                    "${notificationId}_advance_time",
                    triggerAtMillis
                )
                .putString(
                    "${notificationId}_advance_title",
                    title
                )
                .putString(
                    "${notificationId}_advance_message",
                    message
                )
                .apply()

            setAlarm(
                context,
                notificationId,
                title,
                message,
                triggerAtMillis,
                false
            )
        }

        // Cancel persistent 2-day-before reminder.
        fun cancelLoanAdvanceReminder(
            context: Context,
            notificationId: Int
        ) {

            cancelNotification(context, notificationId)

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .remove("${notificationId}_advance_time")
                .remove("${notificationId}_advance_title")
                .remove("${notificationId}_advance_message")
                .apply()
        }

        // Cancel automatic EMI alarm and its saved details.
        fun cancelLoanEmi(
            context: Context,
            notificationId: Int
        ) {

            cancelNotification(context, notificationId)

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .remove("${notificationId}_time")
                .remove("${notificationId}_loan_id")
                .remove("${notificationId}_loan_name")
                .remove("${notificationId}_amount")
                .remove("${notificationId}_due_date")
                .remove("${notificationId}_original_due_day")
                .remove("${notificationId}_title")
                .remove("${notificationId}_message")
                .apply()
        }

        // Save an EMI event for JavaScript processing.
        fun savePendingLoanEmi(
            context: Context,
            loanId: String,
            loanName: String,
            amount: Double,
            dueDate: String
        ) {

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            val events = try {
                JSONArray(
                    prefs.getString("pending_events", "[]")
                )
            } catch (_: Exception) {
                JSONArray()
            }

            val eventId = "${loanId}_${dueDate}"

            // Prevent duplicate events.
            for (i in 0 until events.length()) {
                if (
                    events.getJSONObject(i).optString("id") == eventId
                ) {
                    return
                }
            }

            val event = JSONObject().apply {
                put("id", eventId)
                put("loanId", loanId)
                put("loanName", loanName)
                put("amount", amount)
                put("dueDate", dueDate)
            }

            events.put(event)

            prefs.edit()
                .putString("pending_events", events.toString())
                .apply()
        }

        fun getPendingLoanEmis(context: Context): String {

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            return prefs.getString("pending_events", "[]") ?: "[]"
        }

        fun acknowledgeLoanEmi(
            context: Context,
            eventId: String
        ) {

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            val events = try {
                JSONArray(
                    prefs.getString("pending_events", "[]")
                )
            } catch (_: Exception) {
                JSONArray()
            }

            val remaining = JSONArray()

            for (i in 0 until events.length()) {
                val event = events.getJSONObject(i)

                if (event.optString("id") != eventId) {
                    remaining.put(event)
                }
            }

            prefs.edit()
                .putString("pending_events", remaining.toString())
                .apply()
        }

        // Calculate next EMI date using the original due day.
        private fun getNextLoanDueDate(
            dueDate: String,
            originalDueDay: Int
        ): String {

            val parts = dueDate.split("-")

            if (parts.size != 3) return ""

            val year = parts[0].toIntOrNull() ?: return ""
            val month = parts[1].toIntOrNull() ?: return ""

            val calendar = Calendar.getInstance().apply {
                clear()
                set(year, month - 1, 1)
                add(Calendar.MONTH, 1)

                val lastDay = getActualMaximum(
                    Calendar.DAY_OF_MONTH
                )

                set(
                    Calendar.DAY_OF_MONTH,
                    originalDueDay.coerceIn(1, lastDay)
                )
            }

            return String.format(
                Locale.US,
                "%04d-%02d-%02d",
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH)
            )
        }

        // Schedule monthly SIP reminders.
        fun scheduleMonthly(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            firstTriggerAtMillis: Long,
            offsetDays: Int,
            originalDueDay: Int
        ) {

            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            val triggerCalendar = Calendar.getInstance().apply {
                timeInMillis = firstTriggerAtMillis
            }

            prefs.edit()
                .putLong("${notificationId}_time", firstTriggerAtMillis)
                .putString("${notificationId}_title", title)
                .putString("${notificationId}_message", message)
                .putInt(
                    "${notificationId}_due_day",
                    originalDueDay.coerceIn(1, 31)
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

            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            val title = prefs.getString(
                "${notificationId}_title",
                "Fin UniQ SIP Reminder"
            ) ?: "Fin UniQ SIP Reminder"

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

            val alarmManager =
                context.getSystemService(Context.ALARM_SERVICE)
                    as AlarmManager

            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()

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

                    val lastDay = getActualMaximum(
                        Calendar.DAY_OF_MONTH
                    )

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
        
fun restoreOneTimeAlarms(context: Context) {

    val prefs = context.getSharedPreferences(
        ONE_TIME_PREFS,
        Context.MODE_PRIVATE
    )

    val entries = prefs.all.toMap()

    for ((key, value) in entries) {

        if (!key.endsWith("_time") || value !is Long) {
            continue
        }

        val id = key.removeSuffix("_time")
            .toIntOrNull() ?: continue

        val title = prefs.getString(
            "${id}_title",
            "Fin UniQ Reminder"
        ) ?: "Fin UniQ Reminder"

        val message = prefs.getString(
            "${id}_message",
            "Payment is due."
        ) ?: "Payment is due."

        if (value > System.currentTimeMillis()) {

            setAlarm(
                context,
                id,
                title,
                message,
                value,
                false
            )

        } else {

            cancelNotification(context, id)

            prefs.edit()
                .remove("${id}_time")
                .remove("${id}_title")
                .remove("${id}_message")
                .apply()
        }
    }
}

        fun restoreMonthlyAlarms(context: Context) {

            val prefs = context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            )

            for ((key, value) in prefs.all) {

                if (!key.endsWith("_time") || value !is Long) {
                    continue
                }

                val id = key.removeSuffix("_time")
                    .toIntOrNull() ?: continue

                val title = prefs.getString(
                    "${id}_title",
                    "Fin UniQ SIP Reminder"
                ) ?: "Fin UniQ SIP Reminder"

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

                val offsetDays = prefs.getInt(
                    "${id}_offset",
                    0
                )

                val hour = prefs.getInt(
                    "${id}_hour",
                    9
                )

                val minute = prefs.getInt(
                    "${id}_minute",
                    0
                )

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

        // Restore automatic EMI alarms after reboot.
        fun restoreLoanEmiAlarms(context: Context) {

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            val savedEntries = prefs.all.toMap()

            for ((key, value) in savedEntries) {

                if (!key.endsWith("_time") || value !is Long) {
                    continue
                }

                val id = key.removeSuffix("_time")
                    .toIntOrNull() ?: continue

                val loanId = prefs.getString(
                    "${id}_loan_id",
                    ""
                ) ?: ""

                val loanName = prefs.getString(
                    "${id}_loan_name",
                    ""
                ) ?: ""

                val amount = prefs.getString(
                    "${id}_amount",
                    "0"
                )?.toDoubleOrNull() ?: 0.0

                val dueDate = prefs.getString(
                    "${id}_due_date",
                    ""
                ) ?: ""

                val originalDueDay = prefs.getInt(
                    "${id}_original_due_day",
                    dueDate.substringAfterLast("-")
                        .toIntOrNull() ?: 1
                )

                val title = prefs.getString(
                    "${id}_title",
                    ""
                ) ?: ""

                val message = prefs.getString(
                    "${id}_message",
                    ""
                ) ?: ""

                if (
                    loanId.isBlank() ||
                    loanName.isBlank() ||
                    amount <= 0 ||
                    dueDate.isBlank()
                ) {
                    continue
                }

                val triggerTime =
                    if (value <= System.currentTimeMillis()) {
                        System.currentTimeMillis() + 2000
                    } else {
                        value
                    }

                scheduleLoanEmi(
                    context,
                    id,
                    title,
                    message,
                    triggerTime,
                    loanId,
                    loanName,
                    amount,
                    dueDate,
                    originalDueDay
                )
            }
        }

        // Restore 2-day-before EMI reminders after reboot.
        fun restoreLoanAdvanceAlarms(context: Context) {

            val prefs = context.getSharedPreferences(
                LOAN_EMI_PREFS,
                Context.MODE_PRIVATE
            )

            val savedEntries = prefs.all.toMap()

            for ((key, value) in savedEntries) {

                if (
                    !key.endsWith("_advance_time") ||
                    value !is Long
                ) {
                    continue
                }

                val id = key.removeSuffix("_advance_time")
                    .toIntOrNull() ?: continue

                val title = prefs.getString(
                    "${id}_advance_title",
                    ""
                ) ?: ""

                val message = prefs.getString(
                    "${id}_advance_message",
                    ""
                ) ?: ""

                if (title.isBlank() || message.isBlank()) {
                    continue
                }

                if (value > System.currentTimeMillis()) {

                    setAlarm(
                        context,
                        id,
                        title,
                        message,
                        value,
                        false
                    )

                } else {

                    cancelLoanAdvanceReminder(
                        context,
                        id
                    )
                }
            }
        }

        fun createChannel(context: Context) {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Fin UniQ Payment Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description =
                        "Fin UniQ EMI, insurance and SIP reminders"
                }

                val manager = context.getSystemService(
                    Context.NOTIFICATION_SERVICE
                ) as NotificationManager

                manager.createNotificationChannel(channel)
            }
        }
    }

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {

        createChannel(context)

        val id = intent.getIntExtra(
            "notification_id",
            1001
        )

        val title = intent.getStringExtra("title")
            ?: "Fin UniQ Reminder"

        val message = intent.getStringExtra("message")
            ?: "Payment is due."

        val isMonthly = intent.getBooleanExtra(
            "monthly",
            false
        )

        val isLoanEmi = intent.getBooleanExtra(
            "loan_emi",
            false
        )

val isBillAutoPayment = intent.getBooleanExtra(
    "bill_auto_payment",
    false
)

if (isBillAutoPayment) {
    val billId = intent.getStringExtra("bill_id") ?: ""
    val billName = intent.getStringExtra("bill_name") ?: ""

    val amount = intent.getDoubleExtra(
        "bill_amount",
        0.0
    )

    val dueDate = intent.getStringExtra(
        "bill_due_date"
    ) ?: ""

    if (
        billId.isNotBlank() &&
        billName.isNotBlank() &&
        amount > 0 &&
        dueDate.isNotBlank()
    ) {
        savePendingBillAutoPayment(
            context,
            billId,
            billName,
            amount,
            dueDate
        )
    }

    // The event is safely queued. Remove its alarm metadata.
    val prefs = context.getSharedPreferences(
        BILL_AUTO_PREFS,
        Context.MODE_PRIVATE
    )

    prefs.edit()
        .remove("${id}_bill_id")
        .remove("${id}_bill_name")
        .remove("${id}_amount")
        .remove("${id}_due_date")
        .remove("${id}_time")
        .apply()

    // The existing JavaScript bill reminder handles the notification.
    return
}
        
if (isLoanEmi) {

    val loanId = intent.getStringExtra("loan_id") ?: ""
    val loanName = intent.getStringExtra("loan_name") ?: ""

    val amount = intent.getDoubleExtra(
        "loan_amount",
        0.0
    )

    val dueDate = intent.getStringExtra(
        "loan_due_date"
    ) ?: ""

    val originalDueDay = intent.getIntExtra(
        "loan_original_due_day",
        dueDate.substringAfterLast("-")
            .toIntOrNull() ?: 1
    )

    if (
        loanId.isNotBlank() &&
        loanName.isNotBlank() &&
        amount > 0 &&
        dueDate.isNotBlank()
    ) {

        var nextDueDate = dueDate
        val now = System.currentTimeMillis()

        // Record every EMI whose 9 AM due time has passed.
        while (true) {

            val parts = nextDueDate.split("-")

            if (parts.size != 3) break

            val dueCalendar = Calendar.getInstance().apply {
                clear()

                set(
                    parts[0].toInt(),
                    parts[1].toInt() - 1,
                    parts[2].toInt(),
                    9,
                    0,
                    0
                )
            }

            if (dueCalendar.timeInMillis > now) {
                break
            }

            // Save this EMI using its original due date.
            savePendingLoanEmi(
                context,
                loanId,
                loanName,
                amount,
                nextDueDate
            )

            // Move to the next month's EMI date.
            nextDueDate = getNextLoanDueDate(
                nextDueDate,
                originalDueDay
            )

            if (nextDueDate.isBlank()) break
        }

        val nextParts = nextDueDate.split("-")

        if (nextParts.size == 3) {

            val nextCalendar = Calendar.getInstance().apply {
                clear()

                set(
                    nextParts[0].toInt(),
                    nextParts[1].toInt() - 1,
                    nextParts[2].toInt(),
                    9,
                    0,
                    0
                )
            }

            // Schedule the next future automatic EMI.
            scheduleLoanEmi(
                context,
                id,
                title,
                message,
                nextCalendar.timeInMillis,
                loanId,
                loanName,
                amount,
                nextDueDate,
                originalDueDay
            )

            // Schedule its 2-day-before reminder.
            val reminderCalendar =
                nextCalendar.clone() as Calendar

            reminderCalendar.add(
                Calendar.DAY_OF_MONTH,
                -2
            )

            scheduleLoanAdvanceReminder(
                context,
                id - 1,
                "Fin UniQ EMI Reminder",
                "$loanName EMI is due in 2 days.",
                reminderCalendar.timeInMillis
            )
        }
    }
}

        val notification = NotificationCompat.Builder(
            context,
            CHANNEL_ID
        )
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(message)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {

            NotificationManagerCompat
                .from(context)
                .notify(id, notification)

        } catch (_: SecurityException) {
            // Notification permission has not been granted.
        }

        // Schedule the next monthly SIP reminder.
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

            val offsetDays = prefs.getInt(
                "${id}_offset",
                0
            )

            val hour = prefs.getInt(
                "${id}_hour",
                9
            )

            val minute = prefs.getInt(
                "${id}_minute",
                0
            )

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
                context.getSystemService(Context.ALARM_SERVICE)
                    as AlarmManager

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextTime,
                nextIntent
            )
        }
    }
}
