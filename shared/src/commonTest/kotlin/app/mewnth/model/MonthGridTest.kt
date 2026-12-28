package app.mewnth.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MonthGridTest {
    @Test
    fun datesLandUnderTheirWeekdayForEveryWeekStart() {
        for (start in DayOfWeek.entries) for (index in 2024 * 12 until 2032 * 12) {
            val grid = MonthGrid(monthFromIndex(index), start)
            for (day in 1..grid.dayCount) {
                val date = LocalDate(grid.month.year, grid.month.month, day)
                assertEquals(date.dayOfWeek, grid.weekday(grid.column(day)))
                assertEquals(date, grid.dateAt(grid.column(day), grid.row(day)))
            }
        }
    }

    @Test
    fun rowsFollowTheMonth() {
        assertEquals(4, MonthGrid(YearMonth(2027, 2), DayOfWeek.MONDAY).rows)
        assertEquals(6, MonthGrid(YearMonth(2027, 5), DayOfWeek.MONDAY).rows)
        assertNull(MonthGrid(YearMonth(2027, 1), DayOfWeek.MONDAY).dateAt(0, 0))
    }
}
