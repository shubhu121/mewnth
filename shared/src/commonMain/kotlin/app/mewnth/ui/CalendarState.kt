package app.mewnth.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
    data class Stickers(val date: LocalDate) : Sheet
    data class Editor(val date: LocalDate, val occurrence: Occurrence? = null, val initialMinute: Int? = null) : Sheet
    data object Months : Sheet
    data object Themes : Sheet
    data object Settings : Sheet
}

/** State of the calendar screen that outlives a recomposition: today, the open sheet, and the phone's own events. */
@Stable
class CalendarState(val app: Mewnth, internal val clock: Clock = Clock.System) {
    var today by mutableStateOf(clock.todayIn(TimeZoneContext.System.currentTimeZone()))
        private set
    internal var nav by mutableStateOf(ViewNavigation(today))
        private set
    internal var recenter by mutableIntStateOf(0)
        private set
    var deck by mutableStateOf(DeckState(today.yearMonth))
        private set
    var sheet by mutableStateOf<Sheet?>(null)
    var stickerTrayOpen by mutableStateOf(false)
        private set
    val hand = StickerHand()
    var deviceMonths by mutableStateOf(emptyMap<YearMonth, List<Occurrence>>())
        private set
    val handlesBack: Boolean get() = sheet == null && (stickerTrayOpen || nav.canGoBack)

    fun openStickerTray() {
        if (nav.view == CalendarView.Month) stickerTrayOpen = true else sheet = Sheet.Stickers(nav.focus)
    }

    /** Puts back whatever sticker was in hand, so a later tap on a date cannot place it. */
    fun closeStickerTray() {
        stickerTrayOpen = false
        hand.putBack()
    }

    fun openDayLink(value: String?) {
        refreshToday()
        openDay(value?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today)
    }

    fun openDay(date: LocalDate) {
        sheet = null
        recenter++
        navigate(ViewNavigation.directDay(date))
    }

    internal fun selectDay(date: LocalDate) = navigate(nav.openDay(date))

    internal fun openMonth(month: YearMonth = nav.focus.yearMonth) = navigate(nav.openMonth(month))

    internal fun openYear() = navigate(nav.openYear())

    internal fun shiftPeriod(step: Int) = navigate(nav.shift(step))

    internal fun goToToday() {
        today = clock.todayIn(TimeZoneContext.System.currentTimeZone())
        recenter++
        navigate(nav.goToToday(today))
    }

    fun back() {
        when {
            sheet != null -> sheet = null
            stickerTrayOpen -> closeStickerTray()
            nav.canGoBack -> navigate(nav.back())
        }
    }

    private fun navigate(next: ViewNavigation) {
        closeStickerTray()
        val month = next.focus.yearMonth
        if (nav.view == CalendarView.Month && next.view == CalendarView.Month) {
            deck.request(month)
        } else {
            deck = DeckState(month)
        }
        nav = next
    }

    internal fun finishMonthTurn(start: ViewNavigation, month: YearMonth) {
        nav = nav.finishMonthTurn(start, month)
        if (nav.view == CalendarView.Month && nav.focus.yearMonth != month) deck.request(nav.focus.yearMonth)
    }

    fun refreshToday() {
        val now = clock.todayIn(TimeZoneContext.System.currentTimeZone())
        if (now == today) return
        val followingToday = !nav.canGoBack && nav.focus == today
        today = now
        if (followingToday) {
            nav = nav.goToToday(now)
            if (deck.month != now.yearMonth) deck.request(now.yearMonth)
        }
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
