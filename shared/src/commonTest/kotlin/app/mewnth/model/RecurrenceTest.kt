package app.mewnth.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecurrenceTest {
    private fun event(
        start: LocalDate,
        repeat: Repeat,
        end: LocalDate = start,
        until: LocalDate? = null,
        skipped: Set<LocalDate> = emptySet(),
    ) = CalendarEvent(1, "Event", "", start, null, end, null, repeat, until, null, skipped)

    private fun CalendarEvent.starts(from: LocalDate, to: LocalDate) = occurrencesBetween(from, to).map { it.startDate }

    private val january = LocalDate(2027, 1, 1) to LocalDate(2027, 1, 31)

    @Test
    fun aSingleEventShowsOnceAndOnlyInItsRange() {
        val event = event(LocalDate(2027, 1, 14), Repeat.None)
        assertEquals(listOf(LocalDate(2027, 1, 14)), event.starts(january.first, january.second))
        assertEquals(emptyList(), event.starts(LocalDate(2027, 2, 1), LocalDate(2027, 2, 28)))
    }

    @Test
    fun weeklyEventsKeepTheirWeekdayYearsLater() {
        val event = event(LocalDate(2024, 2, 7), Repeat.Weekly)
        assertEquals(
            listOf(6, 13, 20, 27).map { LocalDate(2027, 1, it) },
            event.starts(january.first, january.second),
        )
    }

    @Test
    fun fortnightlyEventsKeepTheirPhase() {
        val event = event(LocalDate(2026, 12, 25), Repeat.Fortnightly)
        assertEquals(listOf(LocalDate(2027, 1, 8), LocalDate(2027, 1, 22)), event.starts(january.first, january.second))
    }

    @Test
    fun weekdayEventsSkipTheWeekend() {
        val event = event(LocalDate(2027, 1, 1), Repeat.Weekdays)
        assertEquals(
            listOf(1, 4, 5, 6, 7, 8).map { LocalDate(2027, 1, it) },
            event.starts(LocalDate(2027, 1, 1), LocalDate(2027, 1, 10)),
        )
    }

    @Test
    fun monthlyOnThe31stSkipsShortMonths() {
        val event = event(LocalDate(2026, 12, 31), Repeat.Monthly)
        assertEquals(
            listOf(LocalDate(2027, 1, 31), LocalDate(2027, 3, 31)),
            event.starts(LocalDate(2027, 1, 1), LocalDate(2027, 4, 30)),
        )
    }

    @Test
    fun aLeapDayBirthdayReturnsInLeapYears() {
        val event = event(LocalDate(2024, 2, 29), Repeat.Yearly)
        assertEquals(listOf(LocalDate(2028, 2, 29)), event.starts(LocalDate(2025, 1, 1), LocalDate(2029, 12, 31)))
    }

    @Test
    fun aTripThatStartedLastMonthStillShows() {
        val event = event(LocalDate(2026, 12, 29), Repeat.None, end = LocalDate(2027, 1, 3))
        assertEquals(listOf(LocalDate(2026, 12, 29)), event.starts(january.first, january.second))
    }

    @Test
    fun aSeriesThatEndsBeforeItStartsNeverHappens() {
        val start = LocalDate(2027, 1, 10)
        assertFalse(event(start, Repeat.Daily, until = LocalDate(2027, 1, 9)).happens())
        assertTrue(event(start, Repeat.Daily, until = start).happens())
        assertTrue(event(start, Repeat.Daily).happens())
        assertTrue(event(start, Repeat.None, until = LocalDate(2027, 1, 9)).happens())
        // 10 January 2027 is a Sunday, so a weekday series that ends that day has no dates either.
        assertFalse(event(start, Repeat.Weekdays, until = start).happens())
    }

    private fun CalendarEvent.fallsOn(date: LocalDate): Boolean = date in starts(date, date)

    @Test
    fun theEarliestStartIsTheFirstThatLeadsToTheDate() {
        val to = LocalDate(2028, 2, 29)
        for (repeat in Repeat.entries) for (days in listOf(0, 1, 6, 13, 14, 27, 59, 400, 1500)) {
            val from = to.minus(days, DateTimeUnit.DAY)
            val tried = generateSequence(from) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= to }
            assertEquals(tried.first { event(it, repeat).fallsOn(to) }, repeat.earliestStart(from, to), "$repeat, $days days")
        }
        val saturday = LocalDate(2027, 1, 16)
        assertEquals(LocalDate(2017, 1, 2), Repeat.Weekdays.earliestStart(LocalDate(2017, 1, 2), saturday))
    }

    @Test
    fun aMovedSeriesFallsOnTheChosenDateAndKeepsItsPlaces() {
        val series = listOf(Repeat.Daily, Repeat.Weekdays, Repeat.Weekly, Repeat.Fortnightly, Repeat.Monthly, Repeat.Yearly)
        for (repeat in series) for (startDay in listOf(4, 15, 29)) for (days in listOf(-40, -3, 1, 28, 31, 200)) {
            val before = event(LocalDate(2027, 1, startDay), repeat)
            val dates = before.starts(before.startDate, LocalDate(2033, 1, 31)).take(6)
            for (from in dates) {
                val to = from.plus(days, DateTimeUnit.DAY)
                if (repeat == Repeat.Weekdays && to.dayOfWeek.isoDayNumber > 5) continue
                val after = before.moved(from, to)
                assertTrue(after.fallsOn(to), "$repeat $from to $to starts ${after.startDate}")
                for (date in dates) {
                    val place = repeat.move(date, from, to)
                    val hasDay = repeat !in listOf(Repeat.Monthly, Repeat.Yearly) || place.day == to.day
                    assertEquals(hasDay, after.fallsOn(place), "$repeat $date became $place when $from moved to $to")
                }
                assertEquals(before, after.moved(to, from), "$repeat $from to $to and back")
            }
        }
    }

    @Test
    fun theEndOfASeriesAndSkippedDatesAreLeftOut() {
        val event = event(
            LocalDate(2027, 1, 4), Repeat.Daily,
            until = LocalDate(2027, 1, 7), skipped = setOf(LocalDate(2027, 1, 5)),
        )
        assertEquals(listOf(4, 6, 7).map { LocalDate(2027, 1, it) }, event.starts(january.first, january.second))
    }
}
