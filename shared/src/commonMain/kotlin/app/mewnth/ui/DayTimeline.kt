package app.mewnth.ui

import app.mewnth.model.MinutesPerDay
import app.mewnth.model.Occurrence
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

internal const val SlotMinutes = 30

internal data class DayBlock(
    val event: Occurrence,
    val start: Int,
    val end: Int,
    val column: Int = 0,
) {
    val bottom get() = maxOf(end, start + SlotMinutes)
}

internal data class DayBand(val blocks: List<DayBlock>, val columns: Int, val bottom: Int)

internal data class DayTimeline(val allDay: List<Occurrence>, val bands: List<DayBand>)

private val Occurrence.endsAtMidnight: Boolean
    get() = source is Occurrence.Source.Device && endMinute == 0 && (startDate < endDate || startMinute != 0)

internal val Occurrence.finishDate: LocalDate
    get() = if (endsAtMidnight) endDate.plus(1, DateTimeUnit.DAY) else endDate

internal fun dayTimeline(date: LocalDate, occurrences: List<Occurrence>): DayTimeline {
    val (allDay, timed) = occurrences.filter { date in it }.partition { it.startMinute == null }
    val blocks = timed.map { event ->
        val start = if (date == event.startDate) checkNotNull(event.startMinute) else 0
        val end = if (date < event.finishDate) MinutesPerDay else event.endMinute ?: start
        DayBlock(event, start, maxOf(start, end))
    }.sortedWith(compareBy<DayBlock> { it.start }.thenByDescending { it.end }.thenBy { it.event.title })

    val bands = mutableListOf<DayBand>()
    var next = 0
    while (next < blocks.size) {
        val placed = mutableListOf<DayBlock>()
        val ends = mutableListOf<Int>()
        var bottom = blocks[next].bottom
        while (next < blocks.size && blocks[next].start < bottom) {
            val block = blocks[next++]
            val free = ends.indexOfFirst { it <= block.start }
            val column = if (free < 0) ends.size else free
            if (free < 0) ends.add(block.bottom) else ends[free] = block.bottom
            placed.add(block.copy(column = column))
            bottom = maxOf(bottom, block.bottom)
        }
        bands.add(DayBand(placed, ends.size, bottom))
    }
    return DayTimeline(allDay.sortedWith(Occurrence.dayOrder), bands)
}
