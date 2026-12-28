package app.mewnth.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus

val YearMonth.index: Int get() = year * 12 + month.number - 1

fun monthFromIndex(index: Int): YearMonth = YearMonth(index.floorDiv(12), index.mod(12) + 1)

val LocalDate.yearMonth: YearMonth get() = YearMonth(year, month)

/** Where each date of a month falls in a seven-column grid that starts on [weekStart]. */
class MonthGrid(val month: YearMonth, val weekStart: DayOfWeek) {
    val leadingBlanks: Int = (month.firstDay.dayOfWeek.isoDayNumber - weekStart.isoDayNumber).mod(7)
    val dayCount: Int = month.numberOfDays
    val rows: Int = (leadingBlanks + dayCount + 6) / 7

    fun weekday(column: Int): DayOfWeek = DayOfWeek((weekStart.isoDayNumber - 1 + column) % 7 + 1)

    fun column(day: Int): Int = (leadingBlanks + day - 1) % 7

    fun row(day: Int): Int = (leadingBlanks + day - 1) / 7

    fun dateAt(column: Int, row: Int): LocalDate? {
        if (column !in 0..6 || row !in 0 until rows) return null
        val offset = row * 7 + column - leadingBlanks
        return if (offset in 0 until dayCount) month.firstDay.plus(offset, DateTimeUnit.DAY) else null
    }
}
