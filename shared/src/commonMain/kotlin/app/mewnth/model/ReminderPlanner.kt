package app.mewnth.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

data class PlannedReminder(
    val eventId: Long,
    val title: String,
    val date: LocalDate,
    val startMinute: Int?,
    val at: LocalDateTime,
) {
    val key: String get() = "$eventId:$date"
}

object ReminderPlanner {
    /** All-day events have no start time, so their reminders count back from this time on the day. */
    val allDayStart = LocalTime(9, 0)
    private const val HorizonDays = 400

    fun between(
        events: List<CalendarEvent>,
        after: LocalDateTime,
        until: LocalDateTime? = null,
        zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
    ): List<PlannedReminder> {
        val lastDay = (until?.date ?: after.date).plus(if (until == null) HorizonDays else 0, DateTimeUnit.DAY)
        return events.asSequence()
            .filter { it.reminderMinutes != null }
            .flatMap { event ->
                val lead = event.reminderMinutes!!
                event.copy(endDate = event.startDate)
                    .occurrencesBetween(after.date, lastDay.plus(lead / MinutesPerDay + 1, DateTimeUnit.DAY))
                    .asSequence()
                    .map { occurrence ->
                        val start = occurrence.startDate.atTime(occurrence.startMinute?.let(::timeOfMinute) ?: allDayStart)
                        PlannedReminder(
                            eventId = event.id,
                            title = event.title,
                            date = occurrence.startDate,
                            startMinute = occurrence.startMinute,
                            at = start.toInstant(zone).minus(lead, DateTimeUnit.MINUTE).toLocalDateTime(zone),
                        )
                    }
            }
            .filter { it.at > after && (until == null || it.at <= until) }
            .sortedBy { it.at }
            .toList()
    }
}

const val MinutesPerDay = 24 * 60

fun timeOfMinute(minute: Int): LocalTime = LocalTime(minute / 60, minute % 60)

val LocalTime.minuteOfDay: Int get() = hour * 60 + minute
