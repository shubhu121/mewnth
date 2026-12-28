package app.mewnth

import androidx.compose.ui.window.ComposeUIViewController
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.mewnth.data.CalendarContents
import app.mewnth.platform.IosPlatform
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import platform.UIKit.UIViewController

/** What the Swift app calls. The widget extension stays pure Swift and reads the snapshot this writes. */
class MewnthIos(private val writeSnapshot: (String) -> Unit) {
    private val scope: CoroutineScope = MainScope()
    private var pending: Job? = null
    private val app = Mewnth(IosPlatform(onWidgetsChanged = ::publishSoon))
    private val state = CalendarState(app)

    init {
        scope.launch {
            app.events.awaitLoaded()
            publishSoon()
        }
    }

    fun viewController(): UIViewController = ComposeUIViewController {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = state.handlesBack,
            onBackCompleted = state::back,
        )
        App(state)
    }

    fun openDay(date: String) {
        state.openDayLink(date)
    }

    fun becameActive() {
        state.refreshToday()
        scope.launch { app.platform.reminders.schedule(app.events.awaitLoaded().events) }
        publishSoon()
    }

    private fun publishSoon() {
        scope.launch(Dispatchers.Main) {
            pending?.cancel()
            pending = launch(Dispatchers.Default) {
                delay(150)
                writeSnapshot(Json.encodeToString(snapshot(app.events.contents.value)))
            }
        }
    }

    private fun snapshot(contents: CalendarContents): WidgetSnapshot {
        val settings = app.settings.state.value
        val locale = app.platform.locale()
        val from = state.today.minus(1, DateTimeUnit.MONTH)
        val to = state.today.plus(13, DateTimeUnit.MONTH)
        return WidgetSnapshot(
            theme = settings.themeId,
            weekStart = app.weekStart.ordinal + 1,
            weekend = locale.weekend.map { it.ordinal + 1 },
            phoneCalendars = settings.showDeviceCalendars,
            hiddenCalendars = settings.hiddenCalendars.toList(),
            events = contents.ownOccurrences(from, to).sortedBy { it.startDate }.take(MaxEvents).map {
                WidgetSnapshot.Event(it.title, it.startDate.toString(), it.startMinute, it.lastOccupiedDate.toString())
            },
            stickers = contents.stickers.values.map { WidgetSnapshot.Sticker(it.date.toString(), it.image, it.tilt) },
        )
    }

    private companion object {
        const val MaxEvents = 2000
    }
}

@Serializable
private data class WidgetSnapshot(
    val theme: String,
    val weekStart: Int,
    val weekend: List<Int>,
    val phoneCalendars: Boolean,
    val hiddenCalendars: List<String>,
    val events: List<Event>,
    val stickers: List<Sticker>,
) {
    @Serializable
    data class Event(val title: String, val start: String, val minute: Int? = null, val end: String)

    @Serializable
    data class Sticker(val date: String, val image: String, val tilt: Float)
}
