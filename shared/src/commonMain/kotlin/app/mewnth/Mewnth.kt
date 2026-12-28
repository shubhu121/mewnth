package app.mewnth

import app.mewnth.data.CalendarContents
import app.mewnth.data.EventStore
import app.mewnth.data.Settings
import app.mewnth.data.ThemeLibrary
import app.mewnth.model.Occurrence
import app.mewnth.model.occurrencesBetween
import app.mewnth.platform.Platform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** The app's long-lived objects, shared by the screens, the widgets, and the reminder receivers. */
class Mewnth(val platform: Platform) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = Settings(platform.preferences)
    val themes = ThemeLibrary(platform)
    val events = EventStore(platform, scope)

    val weekStart: DayOfWeek
        get() = settings.state.value.weekStart ?: platform.locale().firstDayOfWeek

    init {
        scope.launch {
            events.awaitLoaded()
            launch {
                events.contents.map { it.events }.distinctUntilChanged().collect(platform.reminders::schedule)
            }
            combine(events.contents, settings.state) { contents, settings -> contents to settings }
                .drop(1)
                .collect { platform.refreshWidgets() }
        }
    }

    suspend fun occurrences(from: LocalDate, to: LocalDate): List<Occurrence> =
        (events.awaitLoaded().ownOccurrences(from, to) + deviceOccurrences(from, to)).sortedWith(Occurrence.dayOrder)

    suspend fun deviceOccurrences(from: LocalDate, to: LocalDate): List<Occurrence> {
        val current = settings.state.value
        val calendars = platform.deviceCalendars
        if (!current.showDeviceCalendars || !calendars.isAllowed()) return emptyList()
        return calendars.occurrences(from, to).filter {
            (it.source as? Occurrence.Source.Device)?.calendarId !in current.hiddenCalendars
        }
    }
}

fun CalendarContents.ownOccurrences(from: LocalDate, to: LocalDate): List<Occurrence> =
    events.flatMap { it.occurrencesBetween(from, to) }
