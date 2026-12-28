package app.mewnth.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

enum class Repeat { None, Daily, Weekdays, Weekly, Fortnightly, Monthly, Yearly }

/** Times are wall-clock minutes of the day, so 9:00 stays 9:00 when the phone changes time zone. */
data class CalendarEvent(
    val id: Long,
    val title: String,
    val note: String,
    val startDate: LocalDate,
    val startMinute: Int?,
    val endDate: LocalDate,
    val endMinute: Int?,
    val repeat: Repeat,
    val repeatUntil: LocalDate?,
    val reminderMinutes: Int?,
    val skippedDates: Set<LocalDate> = emptySet(),
) {
    val isAllDay: Boolean get() = startMinute == null
    val spanDays: Int get() = startDate.daysUntil(endDate)
}

data class Occurrence(
    val source: Source,
    val title: String,
    val note: String,
    val startDate: LocalDate,
    val startMinute: Int?,
    val endDate: LocalDate,
    val endMinute: Int?,
    val color: Int? = null,
) {
    sealed interface Source {
        data class Mewnth(val eventId: Long) : Source
        data class Device(val calendarId: String, val calendarName: String) : Source
    }

    operator fun contains(date: LocalDate): Boolean = date in startDate..endDate

    companion object {
        val dayOrder: Comparator<Occurrence> =
            compareBy({ it.startDate }, { it.startMinute ?: -1 }, { it.title })
    }
}

fun CalendarEvent.occurrencesBetween(from: LocalDate, to: LocalDate): List<Occurrence> =
    startDatesOverlapping(from, to)
        .filter { it !in skippedDates }
        .map { start ->
            Occurrence(
                source = Occurrence.Source.Mewnth(id),
                title = title,
                note = note,
                startDate = start,
                startMinute = startMinute,
                endDate = start.plus(spanDays, DateTimeUnit.DAY),
                endMinute = endMinute,
            )
        }
        .toList()

/** False for a series that ends before its first date, which could never be seen, opened, or deleted. */
fun CalendarEvent.happens(): Boolean =
    repeat == Repeat.None || repeatUntil == null || occurrencesBetween(startDate, repeatUntil).isNotEmpty()

/** Whether the series itself, before any date was skipped, falls on [date]. */
fun CalendarEvent.fallsOn(date: LocalDate): Boolean =
    copy(skippedDates = emptySet()).occurrencesBetween(date, date).any { it.startDate == date }

/**
 * Where [date] of a series goes when the series is moved so that its occurrence on [from] is on [to]. The third
 * occurrence stays the third, however long the months between are. Null when a month or year has no such day.
 */
fun Repeat.move(date: LocalDate, from: LocalDate, to: LocalDate): LocalDate? = when (this) {
    Repeat.Monthly -> monthFromIndex(to.yearMonth.index + date.yearMonth.index - from.yearMonth.index).dayOrNull(to.day)
    Repeat.Yearly -> YearMonth(to.year + date.year - from.year, to.month).dayOrNull(to.day)
    Repeat.Weekdays -> weekdayFromCount(to.weekdayCount + date.weekdayCount - from.weekdayCount)
    else -> date.plus(from.daysUntil(to), DateTimeUnit.DAY)
}

/** The start of a whole series after its occurrence on [from] was moved to [to]. */
fun CalendarEvent.movedStart(from: LocalDate, to: LocalDate): LocalDate {
    val step = if (repeat == Repeat.Yearly) DateTimeUnit.YEAR else DateTimeUnit.MONTH
    // A first month without that day never had an occurrence to show, so the series starts with the next that has one.
    return repeat.move(startDate, from, to)
        ?: generateSequence(startDate.yearMonth.firstDay) { it.plus(1, step) }.firstNotNullOf { repeat.move(it, from, to) }
}

/** Counts Mondays to Fridays. Saturday and Sunday count as the Monday after them. */
private val LocalDate.weekdayCount: Int
    get() {
        val days = toEpochDays().toInt() + 3
        return days.floorDiv(7) * 5 + minOf(days.mod(7), 5)
    }

private fun weekdayFromCount(count: Int): LocalDate =
    LocalDate.fromEpochDays(count.floorDiv(5) * 7 + count.mod(5) - 3)

private fun CalendarEvent.startDatesOverlapping(from: LocalDate, to: LocalDate): Sequence<LocalDate> {
    val first = maxOf(startDate, from.minus(spanDays, DateTimeUnit.DAY))
    val last = if (repeat == Repeat.None) minOf(startDate, to) else minOf(repeatUntil ?: to, to)
    if (first > last) return emptySequence()
    return when (repeat) {
        Repeat.None -> sequenceOf(startDate)
        Repeat.Daily -> everyDays(1, first, last)
        Repeat.Weekdays -> everyDays(1, first, last).filter { it.dayOfWeek.isoDayNumber <= 5 }
        Repeat.Weekly -> everyDays(7, first, last)
        Repeat.Fortnightly -> everyDays(14, first, last)
        Repeat.Monthly -> monthsBetween(first, last).mapNotNull { it.dayOrNull(startDate.day) }
        Repeat.Yearly -> (first.year..last.year).asSequence()
            .mapNotNull { YearMonth(it, startDate.month).dayOrNull(startDate.day) }
    }.filter { it in first..last }
}

private fun CalendarEvent.everyDays(step: Int, first: LocalDate, last: LocalDate): Sequence<LocalDate> {
    val steps = (startDate.daysUntil(first) + step - 1) / step
    return generateSequence(startDate.plus(steps * step, DateTimeUnit.DAY)) { it.plus(step, DateTimeUnit.DAY) }
        .takeWhile { it <= last }
}

private fun monthsBetween(first: LocalDate, last: LocalDate): Sequence<YearMonth> =
    (first.year * 12 + first.month.number - 1..last.year * 12 + last.month.number - 1)
        .asSequence()
        .map(::monthFromIndex)

private fun YearMonth.dayOrNull(day: Int): LocalDate? =
    if (day <= numberOfDays) LocalDate(year, month, day) else null
