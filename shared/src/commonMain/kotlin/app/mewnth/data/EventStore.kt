package app.mewnth.data

import app.mewnth.db.MewnthDatabase
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Repeat
import app.mewnth.model.happens
import app.mewnth.platform.Platform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

data class PlacedSticker(val date: LocalDate, val image: String, val tilt: Float)

data class CalendarContents(
    val events: List<CalendarEvent> = emptyList(),
    val stickers: Map<LocalDate, PlacedSticker> = emptyMap(),
)

enum class SeriesScope { This, ThisAndFuture, All }

class EventStore(platform: Platform, scope: CoroutineScope) {
    private val mutable = MutableStateFlow(CalendarContents())
    val contents: StateFlow<CalendarContents> = mutable.asStateFlow()

    private val writes = Mutex()
    private val database: Deferred<MewnthDatabase> = scope.async(Dispatchers.Default) {
        MewnthDatabase(platform.openDatabase()).also { mutable.value = it.read() }
    }

    suspend fun awaitLoaded(): CalendarContents {
        database.await()
        return contents.value
    }

    /** Saves a new event, or a changed one when [original] is given. [scope] only matters for repeating events. */
    suspend fun save(
        event: CalendarEvent,
        original: CalendarEvent? = null,
        occurrence: LocalDate? = null,
        scope: SeriesScope = SeriesScope.All,
    ) = write {
        when {
            original == null -> insert(event)
            original.repeat == Repeat.None || occurrence == null -> update(event.copy(id = original.id))
            else -> when (scope) {
                SeriesScope.This -> {
                    skip(original.id, occurrence)
                    insert(event.copy(repeat = Repeat.None, repeatUntil = null))
                }
                SeriesScope.ThisAndFuture -> {
                    endSeriesBefore(original, occurrence)
                    insert(event)
                    if (event.repeat == original.repeat) {
                        val later = original.skippedDates.filter { it >= occurrence }
                        skipShifted(mewnthQueries.lastInsertedId().executeAsOne(), later, occurrence.daysUntil(event.startDate))
                    }
                }
                SeriesScope.All -> {
                    val shift = occurrence.daysUntil(event.startDate)
                    val start = original.startDate.plus(shift, DateTimeUnit.DAY)
                    update(
                        event.copy(
                            id = original.id,
                            startDate = start,
                            endDate = start.plus(event.spanDays, DateTimeUnit.DAY),
                        ),
                    )
                    if (event.repeat != original.repeat) {
                        mewnthQueries.deleteSkippedDates(original.id)
                    } else if (shift != 0) {
                        mewnthQueries.deleteSkippedDates(original.id)
                        skipShifted(original.id, original.skippedDates, shift)
                    }
                }
            }
        }
    }

    suspend fun delete(event: CalendarEvent, occurrence: LocalDate, scope: SeriesScope) = write {
        when {
            event.repeat == Repeat.None || scope == SeriesScope.All -> remove(event.id)
            scope == SeriesScope.This ->
                if (event.copy(skippedDates = event.skippedDates + occurrence).happens()) skip(event.id, occurrence) else remove(event.id)
            else -> endSeriesBefore(event, occurrence)
        }
    }

    suspend fun placeSticker(sticker: PlacedSticker) = write {
        mewnthQueries.putSticker(sticker.date.toEpochDays(), sticker.image, sticker.tilt.toDouble())
    }

    suspend fun removeSticker(date: LocalDate) = write {
        mewnthQueries.deleteSticker(date.toEpochDays())
    }

    private suspend fun write(block: MewnthDatabase.() -> Unit) = withContext(Dispatchers.Default) {
        val db = database.await()
        writes.withLock {
            db.transaction { db.block() }
            mutable.value = db.read()
        }
    }

    private fun MewnthDatabase.insert(event: CalendarEvent) = with(event) {
        mewnthQueries.insertEvent(
            title, note, startDate.toEpochDays(), startMinute?.toLong(), endDate.toEpochDays(), endMinute?.toLong(),
            repeat.name, repeatUntil?.toEpochDays(), reminderMinutes?.toLong(),
        )
        Unit
    }

    private fun MewnthDatabase.update(event: CalendarEvent) = with(event) {
        mewnthQueries.updateEvent(
            title, note, startDate.toEpochDays(), startMinute?.toLong(), endDate.toEpochDays(), endMinute?.toLong(),
            repeat.name, repeatUntil?.toEpochDays(), reminderMinutes?.toLong(), id,
        )
        Unit
    }

    private fun MewnthDatabase.remove(id: Long) {
        mewnthQueries.deleteSkippedDates(id)
        mewnthQueries.deleteEvent(id)
    }

    private fun MewnthDatabase.skip(id: Long, date: LocalDate) {
        mewnthQueries.skipDate(id, date.toEpochDays())
    }

    /** Dates that were deleted or changed on their own stay that way when their series moves or is split. */
    private fun MewnthDatabase.skipShifted(id: Long, dates: Collection<LocalDate>, days: Int) =
        dates.forEach { skip(id, it.plus(days, DateTimeUnit.DAY)) }

    private fun MewnthDatabase.endSeriesBefore(event: CalendarEvent, date: LocalDate) {
        val ended = event.copy(repeatUntil = date.minus(1, DateTimeUnit.DAY))
        if (ended.happens()) update(ended) else remove(event.id)
    }

    private fun MewnthDatabase.read(): CalendarContents {
        val skipped = mewnthQueries.skippedDates().executeAsList()
            .groupBy({ it.event_id }, { LocalDate.fromEpochDays(it.day) })
        return CalendarContents(
            events = mewnthQueries.events().executeAsList().map { row ->
                CalendarEvent(
                    id = row.id,
                    title = row.title,
                    note = row.note,
                    startDate = LocalDate.fromEpochDays(row.start_day),
                    startMinute = row.start_minute?.toInt(),
                    endDate = LocalDate.fromEpochDays(row.end_day),
                    endMinute = row.end_minute?.toInt(),
                    repeat = Repeat.entries.firstOrNull { it.name == row.repeat } ?: Repeat.None,
                    repeatUntil = row.repeat_until?.let { LocalDate.fromEpochDays(it) },
                    reminderMinutes = row.reminder_minutes?.toInt(),
                    skippedDates = skipped[row.id].orEmpty().toSet(),
                )
            },
            stickers = mewnthQueries.stickers().executeAsList()
                .map { PlacedSticker(LocalDate.fromEpochDays(it.day), it.image, it.tilt.toFloat()) }
                .associateBy { it.date },
        )
    }
}
