package app.mewnth.platform

import android.Manifest.permission.READ_CALENDAR
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import app.mewnth.model.Occurrence
import app.mewnth.model.minuteOfDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Reads events of calendars synced to the phone. It never writes to them. */
internal class AndroidCalendars(
    private val context: Context,
    private val permissions: PermissionRequester,
) : DeviceCalendars {
    override val changes: Flow<Unit> = callbackFlow {
        if (!isAllowed()) {
            awaitClose()
            return@callbackFlow
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(Instances.CONTENT_URI, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    override fun isAllowed(): Boolean =
        context.checkSelfPermission(READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override suspend fun requestAccess(): Boolean = permissions.request(READ_CALENDAR)

    override suspend fun calendars(): List<DeviceCalendar> = query(
        Calendars.CONTENT_URI,
        arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.CALENDAR_COLOR),
        Calendars.CALENDAR_DISPLAY_NAME,
    ) { DeviceCalendar(getString(0), getString(1).orEmpty(), getString(2).orEmpty(), getInt(3)) }

    override suspend fun occurrences(from: LocalDate, to: LocalDate): List<Occurrence> {
        val zone = TimeZoneContext.System.currentTimeZone()
        // All-day events are stored in UTC, so the query is a day wider on both sides than the dates asked for.
        val begin = from.minus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
        val end = to.plus(2, DateTimeUnit.DAY).atStartOfDayIn(zone)
        val uri = Instances.CONTENT_URI.buildUpon().let {
            ContentUris.appendId(it, begin.toEpochMilliseconds())
            ContentUris.appendId(it, end.toEpochMilliseconds())
            it.build()
        }
        return query(uri, Columns, Instances.BEGIN) { occurrence(zone) }
            .filter { it.startDate <= to && it.endDate >= from }
    }

    private fun Cursor.occurrence(zone: TimeZone): Occurrence {
        val allDay = getInt(4) != 0
        val eventZone = if (allDay) TimeZone.UTC else zone
        val begin = getLong(2)
        val start = Instant.fromEpochMilliseconds(begin).toLocalDateTime(eventZone)
        val end = Instant.fromEpochMilliseconds(getLong(3)).toLocalDateTime(eventZone)
        // An end at midnight belongs to the day before.
        val lastDay = Instant.fromEpochMilliseconds(maxOf(begin, getLong(3) - 1)).toLocalDateTime(eventZone).date
        return Occurrence(
            source = Occurrence.Source.Device(getString(6), getString(7).orEmpty()),
            title = getString(0).orEmpty(),
            note = getString(1).orEmpty(),
            startDate = start.date,
            startMinute = if (allDay) null else start.time.minuteOfDay,
            endDate = lastDay,
            endMinute = if (allDay) null else end.time.minuteOfDay,
            color = getInt(5),
            deviceFinishDate = if (allDay) null else end.date,
        )
    }

    private suspend fun <T> query(uri: Uri, columns: Array<String>, order: String, row: Cursor.() -> T): List<T> {
        if (!isAllowed()) return emptyList()
        return withContext(Dispatchers.IO) {
            context.contentResolver.query(uri, columns, null, null, order)?.use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.row()) }
            }.orEmpty()
        }
    }

    private companion object {
        val Columns = arrayOf(
            Instances.TITLE,
            Instances.EVENT_LOCATION,
            Instances.BEGIN,
            Instances.END,
            Instances.ALL_DAY,
            Instances.DISPLAY_COLOR,
            Instances.CALENDAR_ID,
            Instances.CALENDAR_DISPLAY_NAME,
        )
    }
}
