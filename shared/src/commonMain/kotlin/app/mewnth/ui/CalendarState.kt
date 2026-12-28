package app.mewnth.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.mewnth.Mewnth
import app.mewnth.model.Occurrence
import app.mewnth.model.index
import app.mewnth.model.monthFromIndex
import app.mewnth.model.yearMonth
import app.mewnth.ownOccurrences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

sealed interface Sheet {
    data class Day(val date: LocalDate) : Sheet
    data class Editor(val date: LocalDate, val occurrence: Occurrence? = null) : Sheet
    data object Themes : Sheet
    data object Settings : Sheet
}

/** State of the calendar screen that outlives a recomposition: today, the open sheet, and the phone's own events. */
@Stable
class CalendarState(val app: Mewnth, private val clock: Clock = Clock.System) {
    var today by mutableStateOf(clock.todayIn(TimeZoneContext.System.currentTimeZone()))
        private set
    val deck = DeckState(today.yearMonth)
    var sheet by mutableStateOf<Sheet?>(null)
    var stickerTrayOpen by mutableStateOf(false)
        private set
    val hand = StickerHand()
    var deviceMonths by mutableStateOf(emptyMap<YearMonth, List<Occurrence>>())
        private set

    fun openStickerTray() {
        stickerTrayOpen = true
    }

    /** Puts back whatever sticker was in hand, so a later tap on a date cannot place it. */
    fun closeStickerTray() {
        stickerTrayOpen = false
        hand.putBack()
    }

    fun openDay(date: LocalDate) {
        closeStickerTray()
        sheet = Sheet.Day(date)
        if (date.yearMonth != deck.month) deck.request(date.yearMonth)
    }

    fun refreshToday() {
        val now = clock.todayIn(TimeZoneContext.System.currentTimeZone())
        if (now == today) return
        val wasOnToday = deck.month == today.yearMonth
        today = now
        if (wasOnToday) deck.request(now.yearMonth)
    }

    /** Keeps today's mark right when the app stays open past midnight. */
    suspend fun followMidnight() {
        while (true) {
            refreshToday()
            val zone = TimeZoneContext.System.currentTimeZone()
            val next = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
            delay((next - clock.now()).inWholeMilliseconds.coerceIn(500, 3_600_000))
        }
    }

    /** Loads the phone's calendars around the visible month, again whenever they change. */
    suspend fun followDeviceCalendars(month: YearMonth) {
        combine(app.settings.state, app.platform.deviceCalendars.changes.onStart { emit(Unit) }) { settings, _ -> settings }
            .collectLatest { settings ->
                if (!settings.showDeviceCalendars) {
                    deviceMonths = emptyMap()
                    return@collectLatest
                }
                val months = (-2..2).map { monthFromIndex(month.index + it) }
                val all = app.deviceOccurrences(months.first().firstDay, months.last().lastDay)
                deviceMonths = months.associateWith { shown ->
                    all.filter { it.startDate <= shown.lastDay && it.endDate >= shown.firstDay }
                }
            }
    }

    fun occurrences(month: YearMonth): List<Occurrence> =
        (app.events.contents.value.ownOccurrences(month.firstDay, month.lastDay) + deviceMonths[month].orEmpty())
            .sortedWith(Occurrence.dayOrder)
}

fun List<Occurrence>.countsIn(month: YearMonth): Map<LocalDate, Int> {
    val counts = HashMap<LocalDate, Int>()
    for (occurrence in this) {
        val first = maxOf(occurrence.startDate, month.firstDay)
        val last = minOf(occurrence.endDate, month.lastDay)
        for (offset in 0..first.daysUntil(last)) {
            val date = first.plus(offset, DateTimeUnit.DAY)
            counts[date] = (counts[date] ?: 0) + 1
        }
    }
    return counts
}
