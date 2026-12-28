package app.mewnth.platform

import app.mewnth.model.Occurrence
import app.mewnth.model.minuteOfDay
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toKotlinInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toNSDate
import platform.CoreGraphics.CGColorGetComponents
import platform.CoreGraphics.CGColorGetNumberOfComponents
import platform.CoreGraphics.CGColorRef
import platform.EventKit.EKAuthorizationStatusFullAccess
import platform.EventKit.EKCalendar
import platform.EventKit.EKEntityType
import platform.EventKit.EKEvent
import platform.EventKit.EKEventStore
import platform.EventKit.EKEventStoreChangedNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/** Reads the phone's calendars through EventKit. It never writes to them. */
@OptIn(ExperimentalForeignApi::class)
internal class IosCalendars : DeviceCalendars {
    private val store = EKEventStore()

    override val changes: Flow<Unit> = callbackFlow {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(EKEventStoreChangedNotification, store, NSOperationQueue.mainQueue) {
            trySend(Unit)
        }
        awaitClose { center.removeObserver(observer) }
    }.conflate()

    override fun isAllowed(): Boolean =
        EKEventStore.authorizationStatusForEntityType(EKEntityType.EKEntityTypeEvent) == EKAuthorizationStatusFullAccess

    override suspend fun requestAccess(): Boolean {
        val answer = CompletableDeferred<Boolean>()
        store.requestFullAccessToEventsWithCompletion { granted, _ -> answer.complete(granted) }
        return answer.await()
    }

    override suspend fun calendars(): List<DeviceCalendar> =
        store.calendarsForEntityType(EKEntityType.EKEntityTypeEvent).filterIsInstance<EKCalendar>().map {
            DeviceCalendar(it.calendarIdentifier, it.title, it.source?.title.orEmpty(), argb(it.CGColor))
        }.sortedBy { it.name }

    override suspend fun occurrences(from: LocalDate, to: LocalDate): List<Occurrence> {
        if (!isAllowed()) return emptyList()
        return withContext(Dispatchers.IO) {
            val zone = TimeZoneContext.System.currentTimeZone()
            val range = store.predicateForEventsWithStartDate(
                from.atStartOfDayIn(zone).toNSDate(),
                to.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toNSDate(),
                null,
            )
            store.eventsMatchingPredicate(range).filterIsInstance<EKEvent>().map { event ->
                val begin = checkNotNull(event.startDate).toKotlinInstant()
                val end = checkNotNull(event.endDate).toKotlinInstant()
                val start = begin.toLocalDateTime(zone)
                val finish = if (event.allDay) null else end.toLocalDateTime(zone)
                val calendar = event.calendar
                Occurrence(
                    source = Occurrence.Source.Device(calendar?.calendarIdentifier.orEmpty(), calendar?.title.orEmpty()),
                    title = event.title.orEmpty(),
                    note = event.location.orEmpty(),
                    startDate = start.date,
                    startMinute = if (event.allDay) null else start.time.minuteOfDay,
                    endDate = maxOf(begin, end - 1.seconds).toLocalDateTime(zone).date,
                    endMinute = finish?.time?.minuteOfDay,
                    color = calendar?.let { argb(it.CGColor) },
                    deviceFinishDate = finish?.date,
                )
            }.filter { it.startDate <= to && it.endDate >= from }
        }
    }

    private fun argb(color: CGColorRef?): Int {
        val parts = CGColorGetComponents(color) ?: return 0xFF888888.toInt()
        val isGray = CGColorGetNumberOfComponents(color) < 3uL
        fun channel(index: Int) = (parts[if (isGray) 0 else index] * 255).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
    }
}
