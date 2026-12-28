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
    fun turningASeriesIntoOneEventShowsItEvenIfItsFirstDateWasDeleted() = runBlocking {
        app.events.save(weekly)
        app.events.delete(stored().single(), first, SeriesScope.This)
        val day = LocalDate(2027, 1, 18)
        app.events.save(weekly.copy(startDate = day, endDate = day, repeat = Repeat.None), stored().single(), day, SeriesScope.All)
        assertEquals(listOf(4 to "Pottery"), titles())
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
