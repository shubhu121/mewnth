package app.mewnth

import app.mewnth.data.PlacedSticker
import app.mewnth.data.SeriesScope
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Repeat
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class EventStoreTest {
    private val app = Mewnth(TestPlatform())
    private val first = LocalDate(2027, 1, 4)
    private val weekly = CalendarEvent(0, "Pottery", "", first, 1080, first, 1140, Repeat.Weekly, null, 30)

    private fun stored() = app.events.contents.value.events

    private fun titles() = runBlocking {
        app.occurrences(LocalDate(2027, 1, 1), LocalDate(2027, 1, 31)).map { it.startDate.day to it.title }
    }

    @Test
    fun changingOneOfASeriesLeavesTheRest() = runBlocking {
        app.events.save(weekly)
        val day = LocalDate(2027, 1, 11)
        app.events.save(weekly.copy(title = "Glazing", startDate = day, endDate = day), stored().single(), day, SeriesScope.This)
        assertEquals(listOf(4 to "Pottery", 11 to "Glazing", 18 to "Pottery", 25 to "Pottery"), titles())
    }

    @Test
    fun changingLaterOnesSplitsTheSeries() = runBlocking {
        app.events.save(weekly)
        val day = LocalDate(2027, 1, 18)
        app.events.save(weekly.copy(title = "Glazing", startDate = day, endDate = day), stored().single(), day, SeriesScope.ThisAndFuture)
        assertEquals(listOf(4 to "Pottery", 11 to "Pottery", 18 to "Glazing", 25 to "Glazing"), titles())
    }

    @Test
    fun movingAWholeSeriesFromALaterDateKeepsItsStart() = runBlocking {
        app.events.save(weekly)
        app.events.delete(stored().single(), LocalDate(2027, 1, 11), SeriesScope.This)
        val moved = LocalDate(2027, 1, 19)
        app.events.save(weekly.copy(startDate = moved, endDate = moved), stored().single(), LocalDate(2027, 1, 18), SeriesScope.All)
        assertEquals(listOf(5 to "Pottery", 19 to "Pottery", 26 to "Pottery"), titles())
    }

    @Test
    fun splittingASeriesKeepsDatesThatWereDeletedLater() = runBlocking {
        app.events.save(weekly)
        app.events.delete(stored().single(), LocalDate(2027, 1, 25), SeriesScope.This)
        val day = LocalDate(2027, 1, 18)
        app.events.save(weekly.copy(title = "Glazing", startDate = day, endDate = day), stored().single(), day, SeriesScope.ThisAndFuture)
        assertEquals(listOf(4 to "Pottery", 11 to "Pottery", 18 to "Glazing"), titles())
    }

    @Test
    fun splittingASeriesDoesNotDoubleADateThatWasChangedOnItsOwn() = runBlocking {
        app.events.save(weekly)
        val changed = LocalDate(2027, 1, 25)
        app.events.save(weekly.copy(title = "Kiln", startDate = changed, endDate = changed), stored().single(), changed, SeriesScope.This)
        val from = LocalDate(2027, 1, 18)
        val moved = LocalDate(2027, 1, 19)
        val series = stored().single { it.repeat == Repeat.Weekly }
        app.events.save(weekly.copy(startDate = moved, endDate = moved), series, from, SeriesScope.ThisAndFuture)
        assertEquals(listOf(4 to "Pottery", 11 to "Pottery", 19 to "Pottery", 25 to "Kiln"), titles())
    }

    @Test
    fun turningASeriesIntoOneEventKeepsTheDateOnScreen() = runBlocking {
        app.events.save(weekly)
        app.events.delete(stored().single(), first, SeriesScope.This)
        val day = LocalDate(2027, 1, 18)
        app.events.save(weekly.copy(startDate = day, endDate = day, repeat = Repeat.None), stored().single(), day, SeriesScope.All)
        assertEquals(listOf(18 to "Pottery"), titles())
    }

    @Test
    fun repeatingAWeekendSeriesOnWeekdaysKeepsItsEarlierDates() = runBlocking {
        val saturday = LocalDate(2027, 1, 2)
        app.events.save(weekly.copy(startDate = saturday, endDate = saturday))
        val shown = LocalDate(2027, 1, 16)
        app.events.save(weekly.copy(startDate = shown, endDate = shown, repeat = Repeat.Weekdays), stored().single(), shown, SeriesScope.All)
        assertEquals(LocalDate(2027, 1, 4), dates(LocalDate(2027, 1, 1), LocalDate(2027, 1, 31)).first())
    }

    @Test
    fun aNewWayOfRepeatingStartsAsEarlyAsItCan() = runBlocking {
        fun change(from: CalendarEvent, shown: LocalDate, to: Repeat): List<LocalDate> = runBlocking {
            app.events.save(from)
            app.events.save(from.copy(startDate = shown, endDate = shown, repeat = to), stored().single(), shown, SeriesScope.All)
            dates(LocalDate(2027, 1, 1), LocalDate(2027, 3, 31)).also { app.events.delete(stored().single(), shown, SeriesScope.All) }
        }
        val saturday = LocalDate(2027, 1, 2)
        val weekdays = weekly.copy(startDate = saturday, endDate = saturday, repeat = Repeat.Weekdays)
        assertEquals(
            listOf(saturday, LocalDate(2027, 2, 2), LocalDate(2027, 3, 2)),
            change(weekdays, LocalDate(2027, 2, 2), Repeat.Monthly),
        )
        assertEquals(
            listOf(LocalDate(2027, 1, 15), LocalDate(2027, 2, 15), LocalDate(2027, 3, 15)),
            change(weekly, LocalDate(2027, 3, 15), Repeat.Monthly),
        )
        assertEquals(LocalDate(2027, 1, 5), change(weekdays, LocalDate(2027, 2, 2), Repeat.Weekly).first())
        assertEquals(first, change(weekly, LocalDate(2027, 1, 18), Repeat.Daily).first())
    }

    private fun monthly(start: LocalDate) = weekly.copy(startDate = start, endDate = start, repeat = Repeat.Monthly)

    private fun dates(from: LocalDate, to: LocalDate) = runBlocking { app.occurrences(from, to).map { it.startDate } }

    @Test
    fun movingAWholeMonthlySeriesLandsOnTheChosenDay() = runBlocking {
        app.events.save(monthly(LocalDate(2027, 1, 15)))
        val chosen = LocalDate(2027, 3, 15)
        app.events.save(monthly(chosen), stored().single(), LocalDate(2027, 2, 15), SeriesScope.All)
        assertEquals(
            listOf(LocalDate(2027, 2, 15), chosen, LocalDate(2027, 4, 15)),
            dates(LocalDate(2027, 1, 1), LocalDate(2027, 4, 30)),
        )
    }

    @Test
    fun movingAMonthlySeriesToThe31stStartsInAMonthThatHasOne() = runBlocking {
        app.events.save(monthly(LocalDate(2027, 2, 10)))
        val chosen = LocalDate(2027, 3, 31)
        app.events.save(monthly(chosen), stored().single(), LocalDate(2027, 3, 10), SeriesScope.All)
        assertEquals(listOf(chosen, LocalDate(2027, 5, 31)), dates(LocalDate(2027, 1, 1), LocalDate(2027, 6, 30)))
    }

    @Test
    fun movingAMonthlySeriesToThe31stAndBackLosesNothing() = runBlocking {
        app.events.save(monthly(LocalDate(2027, 2, 10)))
        app.events.delete(stored().single(), LocalDate(2027, 4, 10), SeriesScope.This)
        val before = dates(LocalDate(2027, 1, 1), LocalDate(2027, 12, 31))
        val tenth = LocalDate(2027, 3, 10)
        val last = LocalDate(2027, 3, 31)
        app.events.save(monthly(last), stored().single(), tenth, SeriesScope.All)
        assertEquals(listOf(last, LocalDate(2027, 5, 31), LocalDate(2027, 7, 31)), dates(LocalDate(2027, 1, 1), LocalDate(2027, 7, 31)))
        app.events.save(monthly(last).copy(title = "Renamed"), stored().single(), last, SeriesScope.All)
        app.events.save(monthly(tenth), stored().single(), last, SeriesScope.All)
        assertEquals(before, dates(LocalDate(2027, 1, 1), LocalDate(2027, 12, 31)))
        assertEquals(LocalDate(2027, 2, 10), before.first())
    }

    @Test
    fun aDeletedFebruaryIsRememberedWhileTheSeriesIsOnThe31st() = runBlocking {
        val tenth = LocalDate(2027, 1, 10)
        val last = LocalDate(2027, 1, 31)
        app.events.save(monthly(tenth))
        app.events.delete(stored().single(), LocalDate(2027, 2, 10), SeriesScope.This)
        app.events.save(monthly(last), stored().single(), tenth, SeriesScope.All)
        assertEquals(listOf(last, LocalDate(2027, 3, 31)), dates(LocalDate(2027, 1, 1), LocalDate(2027, 4, 30)))
        app.events.save(monthly(tenth), stored().single(), last, SeriesScope.All)
        assertEquals(listOf(tenth, LocalDate(2027, 3, 10), LocalDate(2027, 4, 10)), dates(LocalDate(2027, 1, 1), LocalDate(2027, 4, 30)))
    }

    @Test
    fun movingAYearlySeriesToALeapDayAndBackLosesNothing() = runBlocking {
        val yearly = { date: LocalDate -> monthly(date).copy(repeat = Repeat.Yearly) }
        app.events.save(yearly(LocalDate(2027, 2, 10)))
        app.events.delete(stored().single(), LocalDate(2029, 2, 10), SeriesScope.This)
        val before = dates(LocalDate(2027, 1, 1), LocalDate(2033, 12, 31))
        val tenth = LocalDate(2028, 2, 10)
        val leap = LocalDate(2028, 2, 29)
        app.events.save(yearly(leap), stored().single(), tenth, SeriesScope.All)
        assertEquals(listOf(leap, LocalDate(2032, 2, 29)), dates(LocalDate(2027, 1, 1), LocalDate(2033, 12, 31)))
        app.events.save(yearly(tenth), stored().single(), leap, SeriesScope.All)
        assertEquals(before, dates(LocalDate(2027, 1, 1), LocalDate(2033, 12, 31)))
    }

    @Test
    fun aDeletedMonthStaysDeletedWhenTheSeriesIsSplitOrMoved() = runBlocking {
        for (scope in listOf(SeriesScope.ThisAndFuture, SeriesScope.All)) {
            val start = LocalDate(2027, 1, 15)
            app.events.save(monthly(start))
            app.events.delete(stored().single(), LocalDate(2027, 2, 15), SeriesScope.This)
            val chosen = LocalDate(2027, 2, 15)
            app.events.save(monthly(chosen), stored().single(), start, scope)
            assertEquals(listOf(chosen, LocalDate(2027, 4, 15)), dates(LocalDate(2027, 1, 1), LocalDate(2027, 4, 30)), "$scope")
            app.events.delete(stored().single(), chosen, SeriesScope.All)
        }
    }

    @Test
    fun deletingEveryDateOfASeriesRemovesIt() = runBlocking {
        app.events.save(weekly.copy(repeatUntil = LocalDate(2027, 1, 11)))
        app.events.delete(stored().single(), LocalDate(2027, 1, 11), SeriesScope.This)
        app.events.delete(stored().single(), first, SeriesScope.This)
        assertEquals(emptyList(), stored())
    }

    @Test
    fun deletingAnEventAndASticker() = runBlocking {
        app.events.save(weekly)
        app.events.delete(stored().single(), LocalDate(2027, 1, 18), SeriesScope.ThisAndFuture)
        assertEquals(listOf(4 to "Pottery", 11 to "Pottery"), titles())
        app.events.delete(stored().single(), first, SeriesScope.All)
        assertEquals(emptyList(), titles())

        app.events.placeSticker(PlacedSticker(first, "doodle/stickers/bloom.webp", 4f))
        app.events.placeSticker(PlacedSticker(first, "doodle/stickers/love.webp", 4f))
        assertEquals("doodle/stickers/love.webp", app.events.contents.value.stickers.getValue(first).image)
        app.events.removeSticker(first)
        assertEquals(emptyMap(), app.events.contents.value.stickers)
    }
}
