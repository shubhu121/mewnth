package app.mewnth.android.reminders

import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import app.mewnth.android.MainActivity
import app.mewnth.android.R
import app.mewnth.model.CalendarEvent
import app.mewnth.model.ReminderPlanner
import app.mewnth.platform.LocaleInfo
import app.mewnth.platform.PermissionRequester
import app.mewnth.platform.Reminders
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * Keeps one alarm, for the next reminder. When it rings, everything due since the last check is shown and the next
 * alarm is set, so a restart or a changed clock cannot lose a reminder.
 */
class ReminderAlarms(private val context: Context, private val permissions: PermissionRequester) : Reminders {
    private val stored = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    override suspend fun requestPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 || permissions.request(POST_NOTIFICATIONS)

    override fun schedule(events: List<CalendarEvent>) {
        val now = now()
        if (stored.getString(CheckedKey, null) == null) markChecked(now)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val next = ReminderPlanner.between(events, after = now).firstOrNull()
        if (next == null) return alarms.cancel(ring)
        val at = next.at.toInstant(TimeZoneContext.System.currentTimeZone()).toEpochMilliseconds()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring)
        }
    }

    fun showDue(events: List<CalendarEvent>, locale: LocaleInfo) {
        val now = now()
        val since = stored.getString(CheckedKey, null)?.let(LocalDateTime::parse) ?: now
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(Channel, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH),
        )
        if (since < now) {
            ReminderPlanner.between(events, after = since, until = now).takeLast(MaxAtOnce).forEach { reminder ->
                val day = locale.longDate(reminder.date)
                val text = reminder.startMinute?.let { "$day, ${locale.time(it)}" } ?: day
                val open = PendingIntent.getActivity(
                    context, reminder.key.hashCode(), MainActivity.dayIntent(context, reminder.date),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                notifications.notify(
                    reminder.key, 1,
                    NotificationCompat.Builder(context, Channel)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle(reminder.title)
                        .setContentText(text)
                        .setCategory(NotificationCompat.CATEGORY_REMINDER)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setContentIntent(open)
                        .setAutoCancel(true)
                        .build(),
                )
            }
        }
        markChecked(now)
    }

    private fun markChecked(at: LocalDateTime) = stored.edit { putString(CheckedKey, at.toString()) }

    private fun now(): LocalDateTime = Clock.System.now().toLocalDateTime(TimeZoneContext.System.currentTimeZone())

    private companion object {
        const val Channel = "reminders"
        const val CheckedKey = "checkedUntil"
        const val MaxAtOnce = 10
    }
}
