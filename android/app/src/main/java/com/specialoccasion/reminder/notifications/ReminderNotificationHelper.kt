package com.specialoccasion.reminder.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.specialoccasion.reminder.R
import com.specialoccasion.reminder.data.local.entity.EventEntity
import com.specialoccasion.reminder.ui.dashboard.DashboardActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

object ReminderNotificationHelper {

    const val CHANNEL_ID = "special_occasion_reminders"
    const val NOTIFICATION_ID = 2001
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    fun isUpcomingThisYear(eventDate: String): Boolean {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val parsed = runCatching { parser.parse(eventDate) }.getOrNull() ?: return false

        val today = startOfToday()
        val eventCal = Calendar.getInstance().apply { time = parsed }
        val thisYearOccurrence = startOfToday().apply {
            set(Calendar.MONTH, eventCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, eventCal.get(Calendar.DAY_OF_MONTH))
        }
        return !thisYearOccurrence.before(today)
    }

    fun isWithinNextMonths(eventDate: String, months: Int): Boolean {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val parsed = runCatching { parser.parse(eventDate) }.getOrNull() ?: return false

        val today = startOfToday()
        val limit = startOfToday().apply { add(Calendar.MONTH, months) }
        val eventCal = Calendar.getInstance().apply { time = parsed }
        val nextOccurrence = startOfToday().apply {
            set(Calendar.MONTH, eventCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, eventCal.get(Calendar.DAY_OF_MONTH))
        }
        if (nextOccurrence.before(today)) {
            nextOccurrence.add(Calendar.YEAR, 1)
        }
        return !nextOccurrence.before(today) && !nextOccurrence.after(limit)
    }

    fun filterUpcomingWithinTwoDays(events: List<EventEntity>): List<EventEntity> {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val today = startOfToday()

        return events.filter { event ->
            val parsed = runCatching { parser.parse(event.eventDate) }.getOrNull() ?: return@filter false
            val eventCal = Calendar.getInstance().apply { time = parsed }
            val nextOccurrence = startOfToday().apply {
                set(Calendar.MONTH, eventCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, eventCal.get(Calendar.DAY_OF_MONTH))
            }
            if (nextOccurrence.before(today)) {
                nextOccurrence.add(Calendar.YEAR, 1)
            }
            val diffDays = TimeUnit.MILLISECONDS.toDays(nextOccurrence.timeInMillis - today.timeInMillis)
            diffDays in 0L..2L
        }
    }

    private fun startOfToday(): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun showUpcomingNotification(context: Context, upcomingEvents: List<EventEntity>) {
        if (upcomingEvents.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(context)

        val openAppIntent = Intent(context, DashboardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, DismissNotificationReceiver::class.java).apply {
            putExtra(EXTRA_NOTIFICATION_ID, NOTIFICATION_ID)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val summaryText = upcomingEvents.joinToString("\n") {
            "• ${it.title} (${it.category}) — ${it.eventDate}"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Upcoming Special Occasion!")
            .setContentText(
                "${upcomingEvents.first().title} on ${upcomingEvents.first().eventDate}"
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "✕ Close",
                dismissPendingIntent
            )
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Special Occasion Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts at least 2 days before saved birthdays & special occasions"
                enableVibration(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}
