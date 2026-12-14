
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
        private const val BIRTHDAY_PREFS = "fin_uniq_birthday_reminders"

        // ---------------------------------------------------------
        // DATE VALIDATION
        // ---------------------------------------------------------

        private fun isValidDate(date: String): Boolean {

            if (!date.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
                return false
            }

            val parts = date.split("-")

            val year = parts[0].toIntOrNull() ?: return false
            val month = parts[1].toIntOrNull() ?: return false
            val day = parts[2].toIntOrNull() ?: return false

            if (
                year !in 1..9999 ||
                month !in 1..12 ||
                day !in 1..31
            ) {
                return false
            }

            return try {
                Calendar.getInstance().apply {
                    isLenient = false
                    clear()
                    set(year, month - 1, day, 0, 0, 0)
                    timeInMillis
                }
                true
            } catch (_: IllegalArgumentException) {
                false
            }
        }

        // ---------------------------------------------------------
        // PENDING INTENT
        // ---------------------------------------------------------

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
            originalDueDay: Int = 0,
            billAutoPayment: Boolean = false,
            billId: String = "",
            billName: String = "",
            billAmount: Double = 0.0,
            billDueDate: String = "",
            birthday: Boolean = false,
            birthdayName: String = "",
            birthdayDob: String = ""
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

                putExtra("bill_auto_payment", billAutoPayment)
                putExtra("bill_id", billId)
                putExtra("bill_name", billName)
                putExtra("bill_amount", billAmount)
                putExtra("bill_due_date", billDueDate)
                putExtra("birthday_reminder", birthday)
                putExtra("birthday_name", birthdayName)
                putExtra("birthday_dob", birthdayDob)
            }

            return PendingIntent.getBroadcast(
                context,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )
        }

        // ---------------------------------------------------------
        // ALARM
        // ---------------------------------------------------------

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
            originalDueDay: Int = 0,
            billAutoPayment: Boolean = false,
            billId: String = "",
            billName: String = "",
            billAmount: Double = 0.0,
            billDueDate: String = "",
            birthday: Boolean = false,
            birthdayName: String = "",
            birthdayDob: String = ""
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
                originalDueDay,
                billAutoPayment,
                billId,
                billName,
                billAmount,
                billDueDate,
                birthday,
                birthdayName,
                birthdayDob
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

        // ---------------------------------------------------------
        // ORDINARY NOTIFICATIONS
        // ---------------------------------------------------------

        fun cancelNotification(
            context: Context,
            notificationId: Int
        ) {

            cancelAlarm(context, notificationId)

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

        fun schedule(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            triggerAtMillis: Long
        ) {

            if (
                notificationId <= 0 ||
                triggerAtMillis <= System.currentTimeMillis()
            ) {
                return
            }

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

        // ---------------------------------------------------------
        // AUTOMATIC BILL PAYMENT
        // ---------------------------------------------------------

        fun scheduleBillAutoPayment(
            context: Context,
            notificationId: Int,
            billId: String,
            billName: String,
            amount: Double,
            dueDate: String,
            triggerAtMillis: Long
        ) {

            if (
                notificationId <= 0 ||
                billId.isBlank() ||
                billName.isBlank() ||
                !amount.isFinite() ||
                amount <= 0.0 ||
                !isValidDate(dueDate) ||
                triggerAtMillis <= System.currentTimeMillis()
            ) {
                return
            }

            val prefs = context.getSharedPreferences(
                BILL_AUTO_PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .putString("${notificationId}_bill_id", billId)
                .putString("${notificationId}_bill_name", billName)
                .putString("${notificationId}_amount", amount.toString())
                .putString("${notificationId}_due_date", dueDate)
                .putLong("${notificationId}_bill_time", triggerAtMillis)
                .apply()

            setAlarm(
                context = context,
                id = notificationId,
                title = "Fin UniQ Bill Payment",
                message = "$billName payment is due today.",
                time = triggerAtMillis,
                monthly = false,
                billAutoPayment = true,
                billId = billId,
                billName = billName,
                billAmount = amount,
                billDueDate = dueDate
            )
        }

        fun cancelBillAutoPayment(
            context: Context,
            notificationId: Int
        ) {

            cancelAlarm(context, notificationId)

            val prefs = context.getSharedPreferences(
                BILL_AUTO_PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .remove("${notificationId}_bill_id")
                .remove("${notificationId}_bill_name")
                .remove("${notificationId}_amount")
                .remove("${notificationId}_due_date")
                .remove("${notificationId}_bill_time")
                .apply()
        }

        fun savePendingBillAutoPayment(
            context: Context,
            billId: String,
            billName: String,
            amount: Double,
            dueDate: String
        ) {

            if (
                billId.isBlank() ||
                billName.isBlank() ||
                !amount.isFinite() ||
                amount <= 0.0 ||
                !isValidDate(dueDate)
            ) {
                return
            }

            val prefs = context.getSharedPreferences(
                BILL_AUTO_PREFS,
                Context.MODE_PRIVATE
            )

            val events = try {
                JSONArray(
                    prefs.getString("pending_bill_events", "[]")
                )
            } catch (_: Exception) {
                JSONArray()
            }

            val eventId = "${billId}_${dueDate}"

            for (i in 0 until events.length()) {

                val existing = events.optJSONObject(i) ?: continue

                if (existing.optString("id") == eventId) {
                    return
                }
            }

            val event = JSONObject().apply {
                put("id", eventId)
                put("billId", billId)
                put("billName", billName)
                put("amount", amount)
                put("dueDate", dueDate)
            }

            events.put(event)

            prefs.edit()
                .putString("pending_bill_events", events.toString())
                .apply()
        }

        fun getPendingBillAutoPayments(context: Context): String {

            val prefs = context.getSharedPreferences(
                BILL_AUTO_PREFS,
                Context.MODE_PRIVATE
            )

            return prefs.getString(
                "pending_bill_events",
                "[]"
            ) ?: "[]"
        }

        fun acknowledgeBillAutoPayment(
            context: Context,
            eventId: String
        ) {

            if (eventId.isBlank()) return

            val prefs = context.getSharedPreferences(
                BILL_AUTO_PREFS,
                Context.MODE_PRIVATE
            )

            val events = try {
                JSONArray(
                    prefs.getString("pending_bill_events", "[]")
                )
            } catch (_: Exception) {
                JSONArray()
            }

            val remaining = JSONArray()

            for (i in 0 until events.length()) {

                val event = events.optJSONObject(i) ?: continue

                if (event.optString("id") != eventId) {
                    remaining.put(event)
                }
            }

            prefs.edit()
                .putString("pending_bill_events", remaining.toString())
                .apply()
        }

        fun restoreBillAutoPaymentAlarms(context: Context) {

            val prefs = context.getSharedPreferences(
                BILL_AUTO_PREFS,
                Context.MODE_PRIVATE
            )

            val savedEntries = prefs.all.toMap()

            for ((key, value) in savedEntries) {

                if (
                    !key.endsWith("_bill_time") ||
                    value !is Long
                ) {
                    continue
                }

                val id = key.removeSuffix("_bill_time")
                    .toIntOrNull() ?: continue

                val billId = prefs.getString(
                    "${id}_bill_id",
                    ""
                ) ?: ""

                val billName = prefs.getString(
                    "${id}_bill_name",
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

                if (
                    billId.isBlank() ||
                    billName.isBlank() ||
                    !amount.isFinite() ||
                    amount <= 0.0 ||
                    !isValidDate(dueDate)
                ) {
                    cancelBillAutoPayment(context, id)
                    continue
                }

                val triggerTime =
                    if (value <= System.currentTimeMillis()) {
                        System.currentTimeMillis() + 2000
                    } else {
                        value
                    }

                scheduleBillAutoPayment(
                    context,
                    id,
                    billId,
                    billName,
                    amount,
                    dueDate,
                    triggerTime
                )
            }
        }

        // ---------------------------------------------------------
        // AUTOMATIC LOAN EMI
        // ---------------------------------------------------------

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

            if (
                notificationId <= 0 ||
                loanId.isBlank() ||
                loanName.isBlank() ||
                !amount.isFinite() ||
                amount <= 0.0 ||
                triggerAtMillis <= System.currentTimeMillis() ||
                !isValidDate(dueDate) ||
                originalDueDay !in 1..31
            ) {
                return
            }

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

        fun scheduleLoanAdvanceReminder(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            triggerAtMillis: Long
        ) {

            if (
                notificationId <= 0 ||
                triggerAtMillis <= System.currentTimeMillis()
            ) {
                return
            }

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

        fun savePendingLoanEmi(
            context: Context,
            loanId: String,
            loanName: String,
            amount: Double,
            dueDate: String
        ) {

            if (
                loanId.isBlank() ||
                loanName.isBlank() ||
                !amount.isFinite() ||
                amount <= 0.0 ||
                !isValidDate(dueDate)
            ) {
                return
            }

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

            for (i in 0 until events.length()) {

                val event = events.optJSONObject(i) ?: continue

                if (event.optString("id") == eventId) {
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

            if (eventId.isBlank()) return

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

                val event = events.optJSONObject(i) ?: continue

                if (event.optString("id") != eventId) {
                    remaining.put(event)
                }
            }

            prefs.edit()
                .putString("pending_events", remaining.toString())
                .apply()
        }

        // ---------------------------------------------------------
        // LOAN DATE CALCULATION
        // ---------------------------------------------------------

        private fun getNextLoanDueDate(
            dueDate: String,
            originalDueDay: Int
        ): String {

            if (!isValidDate(dueDate)) return ""
            if (originalDueDay !in 1..31) return ""

            val parts = dueDate.split("-")

            val year = parts[0].toIntOrNull() ?: return ""
            val month = parts[1].toIntOrNull() ?: return ""

            return try {

                val calendar = Calendar.getInstance().apply {
                    isLenient = false
                    clear()
                    set(year, month - 1, 1)
                    add(Calendar.MONTH, 1)

                    val lastDay = getActualMaximum(
                        Calendar.DAY_OF_MONTH
                    )

                    set(
                        Calendar.DAY_OF_MONTH,
                        originalDueDay.coerceAtMost(lastDay)
                    )
                }

                String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH) + 1,
                    calendar.get(Calendar.DAY_OF_MONTH)
                )

            } catch (_: IllegalArgumentException) {
                ""
            }
        }

        // ---------------------------------------------------------
        // MONTHLY SIP REMINDERS
        // ---------------------------------------------------------

        fun scheduleMonthly(
            context: Context,
            notificationId: Int,
            title: String,
            message: String,
            firstTriggerAtMillis: Long,
            offsetDays: Int,
            originalDueDay: Int
        ) {

            if (
                notificationId <= 0 ||
                firstTriggerAtMillis <= System.currentTimeMillis() ||
                originalDueDay !in 1..31
            ) {
                return
            }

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
                    originalDueDay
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

            val safeDueDay = dueDay.coerceIn(1, 31)
            val safeHour = hour.coerceIn(0, 23)
            val safeMinute = minute.coerceIn(0, 59)

            val calendar = Calendar.getInstance().apply {
                timeInMillis = afterMillis
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // This loop advances one month each time.
            // It is intentionally separate from the loan EMI safety loop.

            while (true) {

                val candidate = Calendar.getInstance().apply {
                    timeInMillis = calendar.timeInMillis

                    val lastDay = getActualMaximum(
                        Calendar.DAY_OF_MONTH
                    )

                    set(
                        Calendar.DAY_OF_MONTH,
                        safeDueDay.coerceAtMost(lastDay)
                    )
                    set(Calendar.HOUR_OF_DAY, safeHour)
                    set(Calendar.MINUTE, safeMinute)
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

        // ---------------------------------------------------------
        // ANNUAL BIRTHDAY REMINDER
        // ---------------------------------------------------------

        private fun nextBirthdayTime(dob: String): Long {
            val parts = dob.split("-")
            val month = parts[1].toInt()
            val day = parts[2].toInt()
            val now = Calendar.getInstance()
            val year = now.get(Calendar.YEAR)

            fun candidate(targetYear: Int): Calendar {
                return Calendar.getInstance().apply {
                    clear()
                    set(targetYear, month - 1, day, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            }

            fun safeCandidate(targetYear: Int): Calendar {
                return if (month == 2 && day == 29 && !isLeapYear(targetYear)) {
                    candidate(targetYear).apply { set(Calendar.DAY_OF_MONTH, 28) }
                } else candidate(targetYear)
            }

            var next = safeCandidate(year)
            if (next.timeInMillis <= System.currentTimeMillis()) {
                next = safeCandidate(year + 1)
            }
            return next.timeInMillis
        }

        private fun isLeapYear(year: Int): Boolean =
            year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

        fun scheduleBirthdayReminder(
            context: Context,
            notificationId: Int,
            name: String,
            dob: String
        ) {
            if (notificationId <= 0 || name.isBlank() || !isValidDate(dob)) return

            val prefs = context.getSharedPreferences(BIRTHDAY_PREFS, Context.MODE_PRIVATE)
            val trigger = nextBirthdayTime(dob)
            val title = "Happy Birthday, $name! 🎂"
            val message = "Wishing you a wonderful birthday. Have a fantastic year ahead!"

            prefs.edit()
                .putString("${notificationId}_name", name)
                .putString("${notificationId}_dob", dob)
                .putString("${notificationId}_title", title)
                .putString("${notificationId}_message", message)
                .putLong("${notificationId}_birthday_time", trigger)
                .apply()

            setAlarm(
                context,
                notificationId,
                title,
                message,
                trigger,
                false,
                birthday = true,
                birthdayName = name,
                birthdayDob = dob
            )
        }

        fun cancelBirthdayReminder(context: Context, notificationId: Int) {
            cancelAlarm(context, notificationId)
            context.getSharedPreferences(BIRTHDAY_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove("${notificationId}_name")
                .remove("${notificationId}_dob")
                .remove("${notificationId}_title")
                .remove("${notificationId}_message")
                .remove("${notificationId}_birthday_time")
                .apply()
        }

        fun restoreBirthdayAlarms(context: Context) {
            val prefs = context.getSharedPreferences(BIRTHDAY_PREFS, Context.MODE_PRIVATE)
            val entries = prefs.all.toMap()
            for ((key, value) in entries) {
                if (!key.endsWith("_birthday_time") || value !is Long) continue
                val id = key.removeSuffix("_birthday_time").toIntOrNull() ?: continue
                val name = prefs.getString("${id}_name", "") ?: ""
                val dob = prefs.getString("${id}_dob", "") ?: ""
                if (name.isBlank() || !isValidDate(dob)) {
                    cancelBirthdayReminder(context, id)
                } else {
                    scheduleBirthdayReminder(context, id, name, dob)
                }
            }
        }

        // ---------------------------------------------------------
        // RESTORE ONE-TIME ALARMS
        // ---------------------------------------------------------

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

        // ---------------------------------------------------------
        // RESTORE MONTHLY SIP ALARMS
        // ---------------------------------------------------------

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
                    .putLong("${id}_time", scheduledTime)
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

        // ---------------------------------------------------------
        // RESTORE LOAN EMI ALARMS
        // ---------------------------------------------------------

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
                    !amount.isFinite() ||
                    amount <= 0.0 ||
                    !isValidDate(dueDate) ||
                    originalDueDay !in 1..31
                ) {
                    cancelLoanEmi(context, id)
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

        // ---------------------------------------------------------
        // RESTORE LOAN ADVANCE REMINDERS
        // ---------------------------------------------------------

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
                    cancelLoanAdvanceReminder(context, id)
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

        // ---------------------------------------------------------
        // NOTIFICATION CHANNEL
        // ---------------------------------------------------------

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

    // =============================================================
    // RECEIVER
    // =============================================================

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

        val isBirthdayReminder = intent.getBooleanExtra(
            "birthday_reminder",
            false
        )

        // ---------------------------------------------------------
        // BILL AUTO-PAYMENT EVENT
        // ---------------------------------------------------------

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
                amount.isFinite() &&
                amount > 0.0 &&
                isValidDate(dueDate)
            ) {

                savePendingBillAutoPayment(
                    context,
                    billId,
                    billName,
                    amount,
                    dueDate
                )
            }

            val prefs = context.getSharedPreferences(
                BILL_AUTO_PREFS,
                Context.MODE_PRIVATE
            )

            prefs.edit()
                .remove("${id}_bill_id")
                .remove("${id}_bill_name")
                .remove("${id}_amount")
                .remove("${id}_due_date")
                .remove("${id}_bill_time")
                .apply()

            return
        }

        // ---------------------------------------------------------
        // AUTOMATIC LOAN EMI EVENT
        // ---------------------------------------------------------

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
                amount.isFinite() &&
                amount > 0.0 &&
                isValidDate(dueDate) &&
                originalDueDay in 1..31
            ) {

                var nextDueDate = dueDate
                val now = System.currentTimeMillis()

                var safetyCount = 0

                // Process overdue EMI dates, with a maximum of
                // 600 iterations to protect the receiver.

                while (safetyCount < 600) {

                    safetyCount++

                    if (!isValidDate(nextDueDate)) {
                        break
                    }

                    val parts = nextDueDate.split("-")

                    val year = parts[0].toIntOrNull() ?: break
                    val month = parts[1].toIntOrNull() ?: break
                    val day = parts[2].toIntOrNull() ?: break

                    val dueCalendar = try {

                        Calendar.getInstance().apply {
                            isLenient = false
                            clear()

                            set(
                                year,
                                month - 1,
                                day,
                                9,
                                0,
                                0
                            )

                            timeInMillis
                        }

                    } catch (_: IllegalArgumentException) {
                        break
                    }

                    if (dueCalendar.timeInMillis > now) {
                        break
                    }

                    savePendingLoanEmi(
                        context,
                        loanId,
                        loanName,
                        amount,
                        nextDueDate
                    )

                    val calculatedNextDate = getNextLoanDueDate(
                        nextDueDate,
                        originalDueDay
                    )

                    if (calculatedNextDate.isBlank()) {
                        break
                    }

                    nextDueDate = calculatedNextDate
                }

                // Do not schedule another alarm if the safety
                // limit was reached while dates were overdue.

                if (
                    safetyCount < 600 &&
                    isValidDate(nextDueDate)
                ) {

                    val nextParts = nextDueDate.split("-")

                    val nextYear = nextParts[0].toIntOrNull()
                    val nextMonth = nextParts[1].toIntOrNull()
                    val nextDay = nextParts[2].toIntOrNull()

                    if (
                        nextYear != null &&
                        nextMonth != null &&
                        nextDay != null &&
                        nextYear in 1..9999 &&
                        nextMonth in 1..12 &&
                        nextDay in 1..31 &&
                        originalDueDay in 1..31
                    ) {

                        val nextCalendar = try {

                            Calendar.getInstance().apply {
                                isLenient = false
                                clear()

                                set(
                                    nextYear,
                                    nextMonth - 1,
                                    nextDay,
                                    9,
                                    0,
                                    0
                                )

                                timeInMillis
                            }

                        } catch (_: IllegalArgumentException) {
                            null
                        }

                        if (nextCalendar != null) {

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
            }
        }

        // ---------------------------------------------------------
        // SHOW NOTIFICATION
        // ---------------------------------------------------------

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

        if (isBirthdayReminder) {
            val birthdayName = intent.getStringExtra("birthday_name") ?: ""
            val birthdayDob = intent.getStringExtra("birthday_dob") ?: ""
            if (birthdayName.isNotBlank() && isValidDate(birthdayDob)) {
                scheduleBirthdayReminder(context, id, birthdayName, birthdayDob)
            } else {
                cancelBirthdayReminder(context, id)
            }
            return
        }

        // ---------------------------------------------------------
        // NEXT MONTHLY SIP REMINDER
        // ---------------------------------------------------------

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
