package app.mewnth.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.data.ThemeLibrary
import app.mewnth.model.Occurrence
import app.mewnth.model.minuteOfDay
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.MonthScene
import app.mewnth.render.paintGrain
import app.mewnth.resources.Res
import app.mewnth.resources.all_day
import app.mewnth.resources.close
import app.mewnth.resources.device_calendars
import app.mewnth.resources.ends
import app.mewnth.resources.starts
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Clock

@Composable
fun DayView(
    date: LocalDate,
    scene: MonthScene,
    pack: ThemePack,
    themes: ThemeLibrary,
    occurrences: List<Occurrence>,
    onDayClick: (LocalDate) -> Unit,
    onStep: (Int) -> Unit,
    onMonth: () -> Unit,
    onYear: () -> Unit,
    onEdit: (Occurrence) -> Unit,
    onAddAt: (LocalDate, Int) -> Unit,
    onStickers: () -> Unit,
    modifier: Modifier = Modifier,
    margins: PaddingValues = WindowInsets.safeDrawing.asPaddingValues(),
    clock: Clock = Clock.System,
    onBack: () -> Unit = onMonth,
    onPictureShown: () -> Unit = {},
) {
    val type = rememberTypeCase(themes, pack)
    val timeline = remember(date, occurrences) { dayTimeline(date, occurrences) }
    val today = scene.today ?: clock.todayIn(TimeZoneContext.System.currentTimeZone())
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val step by rememberUpdatedState(onStep)
    var phoneEvent by remember(date) { mutableStateOf<Occurrence?>(null) }

    BoxWithConstraints(
        modifier.fillMaxSize()
            .drawBehind {
                drawRect(scene.style.paper)
                if (scene.layout == LayoutKind.Split) paintGrain(size)
            }
            .padding(margins)
            .pointerInput(date, rtl) {
                var travel = 0f
                detectHorizontalDragGestures(
                    onDragStart = { travel = 0f },
                    onDragEnd = {
                        if (abs(travel) >= minOf(64.dp.toPx(), size.width * 0.2f)) {
                            step(if ((travel > 0f) == rtl) 1 else -1)
                        }
                    },
                ) { _, distance -> travel += distance }
            },
    ) {
        val wide = maxWidth >= 660.dp
        val compact = maxHeight < 420.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth()) {
                DayHeading(
                    date, scene, type, pack, themes, onBack, onMonth, onYear, onStickers, onPictureShown,
                    compact = compact && !wide,
                    modifier = Modifier.fillMaxWidth(if (wide) 0.44f else 1f),
                )
                if (wide) DayWeek(date, today, scene, type, onDayClick, onStep, compact = false)
            }
            if (!wide) DayWeek(date, today, scene, type, onDayClick, onStep, compact = compact)
            key(date) {
                val now = if (date == today) currentMinute(clock) else null
                DayTimelineGrid(
                    date, timeline, scene.locale, type, now,
                    onOpen = { event ->
                        when (event.source) {
                            is Occurrence.Source.Mewnth -> onEdit(event)
                            is Occurrence.Source.Device -> phoneEvent = event
                        }
                    },
                    onAdd = { onAddAt(date, it) },
                )
            }
        }
    }
    phoneEvent?.takeIf { it in occurrences }?.let { event ->
        PhoneEvent(event, scene.locale) { phoneEvent = null }
    }
}

@Composable
private fun currentMinute(clock: Clock): Int {
    fun minute() = clock.now().toLocalDateTime(TimeZoneContext.System.currentTimeZone()).time.minuteOfDay
    val time by produceState(minute(), clock) {
        while (true) {
            delay(60_000L - clock.now().toEpochMilliseconds().mod(60_000L))
            value = minute()
        }
    }
    return time
}

@Composable
internal fun Occurrence.displayTitle(): String = title.ifBlank {
    (source as? Occurrence.Source.Device)?.calendarName?.takeIf { it.isNotBlank() }
        ?: stringResource(Res.string.device_calendars)
}

@Composable
private fun PhoneEvent(event: Occurrence, locale: LocaleInfo, close: () -> Unit) {
    val calendar = (event.source as Occurrence.Source.Device).calendarName
    fun at(date: LocalDate, minute: Int?) = listOfNotNull(locale.mediumDate(date), minute?.let(locale::time)).joinToString(" · ")
    AlertDialog(
        onDismissRequest = close,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(event.displayTitle(), style = MaterialTheme.typography.headlineSmall)
                if (calendar.isNotBlank() && event.title.isNotBlank()) Text(calendar, style = MaterialTheme.typography.titleMedium)
                if (event.startMinute == null) Text(stringResource(Res.string.all_day))
                Text("${stringResource(Res.string.starts)}: ${at(event.startDate, event.startMinute)}")
                Text("${stringResource(Res.string.ends)}: ${at(event.finishDate, event.endMinute)}")
                if (event.note.isNotBlank()) Text(event.note)
            }
        },
        confirmButton = { TextButton(close) { Text(stringResource(Res.string.close)) } },
    )
}
