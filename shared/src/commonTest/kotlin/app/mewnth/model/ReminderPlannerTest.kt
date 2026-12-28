package app.mewnth.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderPlannerTest {
    private fun event(day: LocalDate, minute: Int?, lead: Int?, repeat: Repeat = Repeat.None) =
        CalendarEvent(1, "Event", "", day, minute, day, minute, repeat, null, lead)

    @Test
    fun remindersCountBackFromTheStart() {
        val events = listOf(event(LocalDate(2027, 1, 1), 5, lead = 10))
        val planned = ReminderPlanner.between(events, LocalDateTime(2026, 12, 31, 12, 0), zone = TimeZone.UTC)
        assertEquals(listOf(LocalDateTime(2026, 12, 31, 23, 55)), planned.map { it.at })
    }

    @Test
    fun allDayRemindersCountBackFromNine() {
        val events = listOf(event(LocalDate(2027, 1, 8), null, lead = 7 * MinutesPerDay))
        val planned = ReminderPlanner.between(events, LocalDateTime(2026, 12, 30, 0, 0), zone = TimeZone.UTC)
        assertEquals(listOf(LocalDateTime(2027, 1, 1, 9, 0)), planned.map { it.at })
    }

    @Test
    fun onlyRemindersAfterTheLastCheckAreDue() {
        val events = listOf(event(LocalDate(2027, 1, 1), 9 * 60, lead = 0, repeat = Repeat.Daily))
        val due = ReminderPlanner.between(
            events,
            after = LocalDateTime(2027, 1, 2, 9, 0),
            until = LocalDateTime(2027, 1, 4, 9, 0),
            zone = TimeZone.UTC,
        )
        assertEquals(listOf(LocalDate(2027, 1, 3), LocalDate(2027, 1, 4)), due.map { it.date })
    }
}
