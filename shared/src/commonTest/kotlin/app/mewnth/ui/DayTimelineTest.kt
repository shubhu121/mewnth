package app.mewnth.ui

import app.mewnth.model.CalendarEvent
import app.mewnth.model.MinutesPerDay
import app.mewnth.model.Occurrence
import app.mewnth.model.Repeat
import app.mewnth.model.occurrencesBetween
import app.mewnth.model.yearMonth
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DayTimelineTest {
    private val date = LocalDate(2028, 2, 29)
    private val before = LocalDate(2028, 2, 28)
    private val after = LocalDate(2028, 3, 1)
    private val phone = Occurrence.Source.Device("work", "Work")
    private val DayTimeline.blocks get() = bands.flatMap { it.blocks }

    private fun event(start: Int?, end: Int?, id: Long = 1) =
        Occurrence(Occurrence.Source.Mewnth(id), "Plan $id", "", date, start, date, end)

    @Test
    fun emptyDaysAndAllDayRangesUseTheInclusiveDates() {
        val holiday = event(null, null).copy(startDate = before)
        val dinner = event(1200, 1290).copy(startDate = after, endDate = after)
        val items = listOf(holiday, dinner)
        assertEquals(DayTimeline(emptyList(), emptyList()), dayTimeline(LocalDate(2028, 2, 27), items))
        assertEquals(listOf(holiday), dayTimeline(before, items).allDay)
        assertEquals(DayTimeline(listOf(holiday), emptyList()), dayTimeline(date, items))
        assertEquals(listOf(dinner), dayTimeline(after, items).blocks.map { it.event })
    }

    @Test
    fun overnightAndMultiDayBlocksKeepTheOriginalSeriesOccurrence() {
        val series = CalendarEvent(13, "Train", "", before, 1400, after, 90, Repeat.Weekly, null, null)
        val items = series.occurrencesBetween(before, after)
        val blocks = listOf(before, date, after).map { dayTimeline(it, items).blocks.single() }
        assertEquals(listOf(1400 to 1440, 0 to 1440, 0 to 90), blocks.map { it.start to it.end })
        blocks.forEach { assertSame(items.single(), it.event) }
        assertTrue(dayTimeline(date, series.copy(skippedDates = setOf(before)).occurrencesBetween(date, date)).blocks.isEmpty())
    }

    @Test
    fun phoneCalendarsStoreTheLastOccupiedDateForAMidnightFinish() {
        val event = event(1360, 0).copy(source = phone, deviceFinishDate = after)
        assertEquals(after, event.finishDate)
        assertEquals(DayBlock(event, 1360, MinutesPerDay), dayTimeline(date, listOf(event)).blocks.single())
        assertTrue(dayTimeline(after, listOf(event)).blocks.isEmpty())
        val long = event.copy(startDate = before)
        assertEquals(DayBlock(long, 0, MinutesPerDay), dayTimeline(date, listOf(long)).blocks.single())
        val wholeDay = event.copy(startMinute = 0)
        assertEquals(after, wholeDay.finishDate)
        assertEquals(DayBlock(wholeDay, 0, MinutesPerDay), dayTimeline(date, listOf(wholeDay)).blocks.single())
        assertTrue(dayTimeline(after, listOf(wholeDay)).blocks.isEmpty())
        val point = wholeDay.copy(deviceFinishDate = date)
        assertEquals(date, point.finishDate)
        assertEquals(0, dayTimeline(date, listOf(point)).blocks.single().end)
    }

    @Test
    fun aSavedMidnightEndpointAndLateInstantRemainReachable() {
        val midnight = event(1370, 0).copy(startDate = before)
        val point = event(0, 0)
        val instant = event(1439, 1439)
        val items = listOf(instant, midnight, point)
        assertEquals(listOf(DayBlock(midnight, 1370, MinutesPerDay)), dayTimeline(before, items).blocks)
        val blocks = dayTimeline(date, items).blocks
        assertEquals(listOf(DayBlock(point, 0, 0), DayBlock(instant, 1439, 1439)), blocks)
        blocks.forEach { assertEquals(SlotMinutes, it.bottom - it.start) }
    }

    @Test
    fun midnightIsExclusiveForOccupiedDatesButRemainsTheRealFinish() {
        val watch = CalendarEvent(9, "Watch", "", date, 0, after, 0, Repeat.None, null, null)
        val night = watch.occurrencesBetween(date, after).single()
        assertEquals(after, night.finishDate)
        assertEquals(DayBlock(night, 0, MinutesPerDay), dayTimeline(date, listOf(night)).blocks.single())
        assertTrue(after !in night)
        assertTrue(watch.occurrencesBetween(after, after).isEmpty())
        assertTrue(listOf(night).countsIn(after.yearMonth).isEmpty())
        val daily = watch.copy(repeat = Repeat.Daily).occurrencesBetween(after, after)
        assertEquals(listOf(after), daily.map { it.startDate })
        val multi = watch.copy(startDate = before, startMinute = 1380).occurrencesBetween(date, date).single()
        assertEquals(mapOf(before to 1, date to 1), listOf(multi).countsIn(date.yearMonth))
        assertTrue(after !in multi)
        val pastMidnight = watch.copy(endMinute = 1).occurrencesBetween(after, after).single()
        assertEquals(DayBlock(pastMidnight, 0, 1), dayTimeline(after, listOf(pastMidnight)).blocks.single())
        val holiday = watch.copy(startMinute = null, endMinute = null).occurrencesBetween(after, after).single()
        assertEquals(listOf(holiday), dayTimeline(after, listOf(holiday)).allDay)
    }

    @Test
    fun chainedOverlapsReuseFreeColumnsAndLeaveLaterGroupsFullWidth() {
        val timeline = dayTimeline(
            date,
            listOf(event(60, 120), event(10, 200), event(120, 210), event(110, 140), event(210, 240)),
        )
        val blocks = timeline.blocks
        assertEquals(listOf(10, 60, 110, 120, 210), blocks.map { it.start })
        assertEquals(listOf(0, 1, 2, 1, 0), blocks.map { it.column })
        assertEquals(listOf(3 to 210, 1 to 240), timeline.bands.map { it.columns to it.bottom })
    }

    @Test
    fun shortAndCoincidentEventsNeverPaintOverOneAnother() {
        val random = Random(212)
        repeat(60) {
            val events = List(40) { id ->
                val start = random.nextInt(1440)
                event(start, minOf(start + random.nextInt(120), 1439), id.toLong())
            } + listOf(event(60, 65), event(60, 65), event(61, 61))
            val timeline = dayTimeline(date, events)
            assertEquals(events.size, timeline.blocks.size)
            var last = 0
            for (band in timeline.bands) {
                assertTrue(band.blocks.first().start >= last)
                assertEquals(band.blocks.maxOf { it.bottom }, band.bottom)
                last = band.bottom
                for ((i, block) in band.blocks.withIndex()) {
                    assertTrue(block.column in 0 until band.columns)
                    for (other in band.blocks.drop(i + 1).takeWhile { it.start < block.bottom }) {
                        assertTrue(block.column != other.column)
                    }
                }
            }
        }
    }
}
