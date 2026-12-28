package app.mewnth.ui

import app.mewnth.model.yearMonth
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.onDay
import kotlinx.datetime.plus

internal enum class CalendarView { Day, Month, Year }

internal class ViewNavigation private constructor(
    val focus: LocalDate,
    private val preferredDay: Int,
    private val viewsAboveMonth: List<CalendarView>,
) {
    constructor(focus: LocalDate) : this(focus, focus.day, emptyList())

    val view: CalendarView get() = viewsAboveMonth.lastOrNull() ?: CalendarView.Month
    val canGoBack: Boolean get() = viewsAboveMonth.isNotEmpty()

    fun openDay(date: LocalDate) = ViewNavigation(date, date.day, visiting(CalendarView.Day))

    fun openMonth(month: YearMonth = focus.yearMonth) = inMonth(month, CalendarView.Month)

    fun openYear(year: Int = focus.year) = inMonth(YearMonth(year, focus.month), CalendarView.Year)

    fun shift(periods: Int): ViewNavigation {
        if (periods == 0) return this
        return when (view) {
            CalendarView.Day -> openDay(focus.plus(periods, DateTimeUnit.DAY))
            CalendarView.Month -> openMonth(focus.yearMonth.plus(periods, DateTimeUnit.MONTH))
            CalendarView.Year -> openYear(focus.year + periods)
        }
    }

    fun finishMonthTurn(startedFrom: ViewNavigation, month: YearMonth): ViewNavigation {
        if (this !== startedFrom || view != CalendarView.Month || month == focus.yearMonth) return this
        return openMonth(month)
    }

    fun goToToday(today: LocalDate) = ViewNavigation(today, today.day, viewsAboveMonth)

    fun back() = if (canGoBack) ViewNavigation(focus, preferredDay, viewsAboveMonth.dropLast(1)) else this

    private fun inMonth(month: YearMonth, target: CalendarView): ViewNavigation {
        val date = month.onDay(minOf(preferredDay, month.numberOfDays))
        return ViewNavigation(date, preferredDay, visiting(target))
    }

    private fun visiting(target: CalendarView): List<CalendarView> {
        if (target == view) return viewsAboveMonth
        val recent = (viewsAboveMonth - target) + target
        return recent.dropWhile { it == CalendarView.Month }
    }

    companion object {
        fun directDay(date: LocalDate) = ViewNavigation(date).openDay(date)
    }
}
