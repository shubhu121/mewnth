package app.mewnth.ui

import app.mewnth.ui.CalendarView.Day
import app.mewnth.ui.CalendarView.Month
import app.mewnth.ui.CalendarView.Year
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ViewNavigationTest {
    private fun assertRoute(start: ViewNavigation, date: LocalDate, vararg views: CalendarView) {
        var current = start
        for ((index, view) in views.withIndex()) {
            assertEquals(view, current.view)
            assertEquals(date, current.focus)
            if (index < views.lastIndex) {
                assertTrue(current.canGoBack)
                current = current.back()
            }
        }
        assertFalse(current.canGoBack)
        assertSame(current, current.back())
    }

    @Test
    fun monthIsHomeAndChangingPagesNeverPushesAnotherView() {
        val home = ViewNavigation(LocalDate(2027, 1, 31))
        assertRoute(home, LocalDate(2027, 1, 31), Month)
        val december = home.shift(-1)
        assertRoute(december, LocalDate(2026, 12, 31), Month)
        val february = december.shift(2)
        assertRoute(february, LocalDate(2027, 2, 28), Month)
        assertRoute(february.shift(-1), home.focus, Month)
        assertRoute(february.shift(1), LocalDate(2027, 3, 31), Month)
    }

    @Test
    fun dayStepsCrossLeapDayAndNewYearInBothDirections() {
        val leap = ViewNavigation.directDay(LocalDate(2028, 2, 29))
        assertRoute(leap.shift(-1), LocalDate(2028, 2, 28), Day, Month)
        assertRoute(leap.shift(1), LocalDate(2028, 3, 1), Day, Month)
        val end = leap.openDay(LocalDate(2028, 12, 31))
        assertRoute(end.shift(1), LocalDate(2029, 1, 1), Day, Month)
        assertRoute(end.shift(1).shift(-1), end.focus, Day, Month)
    }

    @Test
    fun pickingShortMonthsKeepsTheDesiredDayUntilADateIsChosen() {
        val home = ViewNavigation(LocalDate(2027, 1, 31))
        val april = home.openMonth(YearMonth(2028, 4))
        assertEquals(LocalDate(2028, 4, 30), april.focus)
        val february = april.openMonth(YearMonth(2028, 2))
        assertEquals(LocalDate(2028, 2, 29), february.focus)
        assertEquals(LocalDate(2028, 3, 31), february.openYear().back().shift(1).focus)
        val chosen = february.openDay(february.focus).back()
        assertRoute(chosen.shift(1), LocalDate(2028, 3, 29), Month)
    }

    @Test
    fun aLeapDayReturnsAfterYearChangesAndExplicitPicks() {
        val leap = LocalDate(2096, 2, 29)
        val year = ViewNavigation(leap).openYear()
        val century = year.shift(4)
        assertRoute(century, LocalDate(2100, 2, 28), Year, Month)
        assertRoute(century.shift(-4), leap, Year, Month)
        assertRoute(year.openYear(2097).openYear(2104), LocalDate(2104, 2, 29), Year, Month)
    }

    @Test
    fun turningAwayAndBackRestoresEveryDateInAnOrdinaryAndALeapYear() {
        for (year in 2027..2028) for (month in 1..12) for (date in YearMonth(year, month).days) {
            val home = ViewNavigation(date)
            for (start in listOf(home, home.openDay(date), home.openYear())) {
                for (step in listOf(-13, -1, 1, 13)) {
                    val away = start.shift(step)
                    assertEquals(start.view, away.view)
                    assertEquals(date, away.shift(-step).focus, "$date, ${start.view}, $step")
                }
            }
        }
    }

    @Test
    fun dayMonthYearAndBackUseOneFocusEvenAfterSwiping() {
        val day = ViewNavigation.directDay(LocalDate(2027, 12, 31))
        val year = day.openMonth().openYear()
        assertRoute(year, day.focus, Year, Month, Day, Month)
        assertRoute(year.shift(1), LocalDate(2028, 12, 31), Year, Month, Day, Month)
    }

    @Test
    fun aMonthChosenFromYearKeepsThatYearAndADayTurnUpdatesBothParents() {
        val year = ViewNavigation(LocalDate(2027, 8, 31)).openYear(2028)
        val month = year.openMonth(YearMonth(2028, 2))
        assertRoute(month, LocalDate(2028, 2, 29), Month, Year, Month)
        val day = month.openDay(LocalDate(2028, 2, 28)).shift(2)
        assertRoute(day, LocalDate(2028, 3, 1), Day, Month, Year, Month)
    }

    @Test
    fun aDateTappedInYearReturnsToYearButADirectLinkStartsFresh() {
        val year = ViewNavigation(LocalDate(2026, 12, 1)).openYear()
        val date = LocalDate(2026, 9, 15)
        assertRoute(year.openDay(date), date, Day, Year, Month)
        assertRoute(ViewNavigation.directDay(date), date, Day, Month)
    }

    @Test
    fun todayUsesTheSuppliedLocalDateAndResetsThePreferredDayWithoutChangingScale() {
        val today = LocalDate(2027, 2, 28)
        val month = ViewNavigation(LocalDate(2027, 1, 31)).shift(1)
        assertRoute(month.goToToday(today).shift(1), LocalDate(2027, 3, 28), Month)
        assertRoute(month.openYear(2030).goToToday(today), today, Year, Month)
        assertRoute(month.openDay(LocalDate(2026, 12, 31)).goToToday(today), today, Day, Month)
    }

    @Test
    fun revisitingScalesKeepsOnlyTheLatestVisitAboveHome() {
        val date = LocalDate(2027, 9, 10)
        var state = ViewNavigation(date)
        repeat(100) {
            state = state.openYear().openMonth().openDay(date)
        }
        assertRoute(state, date, Day, Month, Year, Month)
        assertRoute(state.openMonth().openDay(date), date, Day, Month, Year, Month)
    }

    @Test
    fun onlyTheCurrentMonthCanFinishATurn() {
        val start = ViewNavigation(LocalDate(2028, 1, 31))
        val target = YearMonth(2028, 2)
        val turned = start.finishMonthTurn(start, target)
        assertRoute(turned, LocalDate(2028, 2, 29), Month)
        assertSame(turned, turned.finishMonthTurn(start, YearMonth(2028, 3)))
        assertSame(turned, turned.finishMonthTurn(turned, target))
        val year = start.openYear()
        assertSame(year, year.finishMonthTurn(year, target))
        assertSame(start, start.shift(0))
    }

    @Test
    fun aPendingTurnCannotOverrideTodayOrALinkEvenBackInTheSameMonth() {
        val date = LocalDate(2027, 1, 15)
        val start = ViewNavigation(date)
        val target = YearMonth(2027, 3)
        val today = start.goToToday(date)
        assertSame(today, today.finishMonthTurn(start, target))
        val link = ViewNavigation.directDay(date)
        assertSame(link, link.finishMonthTurn(start, target))
        val returned = link.back()
        assertSame(returned, returned.finishMonthTurn(start, target))
        assertRoute(returned.finishMonthTurn(returned, target), LocalDate(2027, 3, 15), Month)
    }
}
