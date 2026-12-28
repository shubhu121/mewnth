package app.mewnth.platform

import app.mewnth.model.CalendarEvent
import app.mewnth.model.ReminderPlanner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.time.Clock

/** Hands the next reminders to iOS, which keeps at most 64 per app. Opening the app tops them up. */
internal class IosReminders(private val locale: () -> LocaleInfo) : Reminders {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    override suspend fun requestPermission(): Boolean {
        val answer = CompletableDeferred<Boolean>()
        val options = UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge
        center.requestAuthorizationWithOptions(options) { granted, _ -> answer.complete(granted) }
        return answer.await()
    }

    override fun schedule(events: List<CalendarEvent>) {
        center.removeAllPendingNotificationRequests()
        val now = Clock.System.now().toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        val planned = ReminderPlanner.between(events, after = now).take(MaxPending)
        if (planned.isEmpty()) return
        val words = locale()
        planned.forEach { reminder ->
            val day = words.longDate(reminder.date)
            val content = UNMutableNotificationContent().apply {
                setTitle(reminder.title)
                setBody(reminder.startMinute?.let { "$day, ${words.time(it)}" } ?: day)
                setSound(UNNotificationSound.defaultSound)
                setUserInfo(mapOf("day" to reminder.date.toString()))
            }
            val at = NSDateComponents().apply {
                year = reminder.at.year.toLong()
                month = reminder.at.month.number.toLong()
                day(reminder.at.day.toLong())
                hour = reminder.at.hour.toLong()
                minute = reminder.at.minute.toLong()
            }
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(at, repeats = false)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(reminder.key, content, trigger), null)
        }
    }

    private fun NSDateComponents.day(value: Long) = setDay(value)

    private companion object {
        const val MaxPending = 60
    }
}
