package app.mewnth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.mewnth.data.SeriesScope
import app.mewnth.model.CalendarEvent
import app.mewnth.model.MinutesPerDay
import app.mewnth.model.Occurrence
import app.mewnth.model.Repeat
import app.mewnth.model.happens
import app.mewnth.platform.LocaleInfo
import app.mewnth.resources.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

private enum class Picking { StartDate, StartTime, EndDate, EndTime, Until }

private data class Draft(
    val title: String,
    val note: String,
    val allDay: Boolean,
    val startDate: LocalDate,
    val startMinute: Int,
    val endDate: LocalDate,
    val endMinute: Int,
    val repeat: Repeat,
    val until: LocalDate?,
    val reminder: Int?,
    val automaticEnd: Boolean = false,
) {
    val isValid: Boolean
        get() = title.isNotBlank() && (endDate > startDate || endDate == startDate && (allDay || endMinute >= startMinute)) &&
            toEvent().happens()

    /** Moving the start keeps the event as long as it was. */
    fun startingAt(date: LocalDate = startDate, minute: Int = startMinute): Draft {
        val length = startDate.daysUntil(endDate) * MinutesPerDay + endMinute - startMinute
        val end = minute + length
        return copy(
            startDate = date,
            startMinute = minute,
            endDate = if (allDay) date.plus(startDate.daysUntil(endDate), DateTimeUnit.DAY) else date.plus(end.floorDiv(MinutesPerDay), DateTimeUnit.DAY),
            endMinute = if (allDay) endMinute else end.mod(MinutesPerDay),
            until = until?.let { maxOf(it, date) },
        )
    }

    fun asAllDay(enabled: Boolean): Draft {
        if (!automaticEnd) return copy(allDay = enabled)
        val end = if (!enabled && endMinute < startMinute) startDate.plus(1, DateTimeUnit.DAY) else startDate
        return copy(allDay = enabled, endDate = end)
    }

    fun toEvent() = CalendarEvent(
        id = 0,
        title = title.trim(),
        note = note.trim(),
        startDate = startDate,
        startMinute = startMinute.takeIf { !allDay },
        endDate = endDate,
        endMinute = endMinute.takeIf { !allDay },
        repeat = repeat,
        repeatUntil = until.takeIf { repeat != Repeat.None },
        reminderMinutes = reminder,
    )
}

private fun newDraft(date: LocalDate): Draft {
    val nextHour = (Clock.System.now().toLocalDateTime(TimeZoneContext.System.currentTimeZone()).time.hour + 1).coerceAtMost(22) * 60
    return Draft("", "", false, date, nextHour, date, nextHour + 60, Repeat.None, null, null, automaticEnd = true)
}

private fun draftOf(event: CalendarEvent, occurrence: Occurrence) = Draft(
    title = event.title,
    note = event.note,
    allDay = event.isAllDay,
    startDate = occurrence.startDate,
    startMinute = event.startMinute ?: (9 * 60),
    endDate = occurrence.endDate,
    endMinute = event.endMinute ?: (10 * 60),
    repeat = event.repeat,
    until = event.repeatUntil,
    reminder = event.reminderMinutes,
)

@Composable
fun EventEditor(state: CalendarState, locale: LocaleInfo, sheet: Sheet.Editor, onClose: () -> Unit) {
    val store = state.app.events
    val scope = rememberCoroutineScope()
    val original = remember(sheet) {
        val id = (sheet.occurrence?.source as? Occurrence.Source.Mewnth)?.eventId
        store.contents.value.events.firstOrNull { it.id == id }
    }
    var draft by remember(sheet) {
        val initial = when {
            original != null && sheet.occurrence != null -> draftOf(original, sheet.occurrence)
            sheet.initialMinute != null -> newDraft(sheet.date).startingAt(minute = sheet.initialMinute)
            else -> newDraft(sheet.date)
        }
        mutableStateOf(initial)
    }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var asking by remember { mutableStateOf<SeriesQuestion?>(null) }
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(sheet) { if (original == null) titleFocus.requestFocus() }

    fun save(scopeOfChange: SeriesScope) {
        scope.launch {
            store.save(draft.toEvent(), original, sheet.occurrence?.startDate, scopeOfChange)
            onClose()
        }
    }

    fun delete(scopeOfChange: SeriesScope) {
        val event = original ?: return
        scope.launch {
            store.delete(event, sheet.occurrence!!.startDate, scopeOfChange)
            onClose()
        }
    }

    Column(
        Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(if (original == null) Res.string.new_event else Res.string.edit_event),
            style = MaterialTheme.typography.headlineSmall,
        )
        OutlinedTextField(
            value = draft.title,
            onValueChange = { draft = draft.copy(title = it) },
            modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
            label = { Text(stringResource(Res.string.event_title)) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        ToggleRow(stringResource(Res.string.all_day), null, draft.allDay) { draft = draft.asAllDay(it) }
        WhenRow(stringResource(Res.string.starts), locale, draft.startDate, draft.startMinute.takeIf { !draft.allDay }, {
            picking = Picking.StartDate
        }) { picking = Picking.StartTime }
        WhenRow(stringResource(Res.string.ends), locale, draft.endDate, draft.endMinute.takeIf { !draft.allDay }, {
            picking = Picking.EndDate
        }) { picking = Picking.EndTime }
        ChoiceRow(
            stringResource(Res.string.repeats),
            Repeat.entries.map { it to stringResource(it.label) },
            draft.repeat,
        ) { draft = draft.copy(repeat = it) }
        if (draft.repeat != Repeat.None) {
            LabelledRow(stringResource(Res.string.repeat_until)) {
                draft.until?.let {
                    TextButton({ draft = draft.copy(until = null) }) { Text(stringResource(Res.string.repeat_forever)) }
                }
                FilledTonalButton({ picking = Picking.Until }) {
                    Text(draft.until?.let(locale::mediumDate) ?: stringResource(Res.string.repeat_forever))
                }
            }
        }
        val reminders = if (draft.allDay) AllDayReminders else TimedReminders
        val known = reminders.any { it.first == draft.reminder }
        ChoiceRow(
            stringResource(Res.string.reminder),
            reminders.map { (minutes, label) -> minutes to stringResource(label) },
            if (known) draft.reminder else null,
        ) { minutes ->
            draft = draft.copy(reminder = minutes)
            if (minutes != null) scope.launch { state.app.platform.reminders.requestPermission() }
        }
        OutlinedTextField(
            value = draft.note,
            onValueChange = { draft = draft.copy(note = it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.event_note)) },
            minLines = 2,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (original != null) {
                TextButton(
                    { if (original.repeat == Repeat.None) delete(SeriesScope.All) else asking = SeriesQuestion.Delete },
                    Modifier.heightIn(min = 50.dp),
                ) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) }
            }
            Button(
                {
                    if (!known) draft = draft.copy(reminder = null)
                    if (original == null || original.repeat == Repeat.None) save(SeriesScope.All) else asking = SeriesQuestion.Save
                },
                Modifier.weight(1f).heightIn(min = 50.dp),
                enabled = draft.isValid,
            ) { Text(stringResource(Res.string.save)) }
        }
    }

    when (picking) {
        Picking.StartDate -> PickDate(draft.startDate, { picking = null }) { draft = draft.startingAt(date = it) }
        Picking.EndDate -> PickDate(draft.endDate, { picking = null }) { draft = draft.copy(endDate = it, automaticEnd = false) }
        Picking.Until -> PickDate(draft.until ?: draft.startDate, { picking = null }) { draft = draft.copy(until = maxOf(it, draft.startDate)) }
        Picking.StartTime -> PickTime(draft.startMinute, locale, { picking = null }) { draft = draft.startingAt(minute = it) }
        Picking.EndTime -> PickTime(draft.endMinute, locale, { picking = null }) { draft = draft.copy(endMinute = it, automaticEnd = false) }
        null -> Unit
    }
    asking?.let { question ->
        AskSeriesScope(question, { asking = null }) { answer ->
            asking = null
            if (question == SeriesQuestion.Save) save(answer) else delete(answer)
        }
    }
}

private val Repeat.label: StringResource
    get() = when (this) {
        Repeat.None -> Res.string.repeat_none
        Repeat.Daily -> Res.string.repeat_daily
        Repeat.Weekdays -> Res.string.repeat_weekdays
        Repeat.Weekly -> Res.string.repeat_weekly
        Repeat.Fortnightly -> Res.string.repeat_fortnightly
        Repeat.Monthly -> Res.string.repeat_monthly
        Repeat.Yearly -> Res.string.repeat_yearly
    }

private val TimedReminders = listOf(
    null to Res.string.reminder_none,
    0 to Res.string.reminder_at_start,
    10 to Res.string.reminder_10_minutes,
    30 to Res.string.reminder_30_minutes,
    60 to Res.string.reminder_1_hour,
    MinutesPerDay to Res.string.reminder_1_day,
)

private val AllDayReminders = listOf(
    null to Res.string.reminder_none,
    0 to Res.string.reminder_that_morning,
    MinutesPerDay to Res.string.reminder_morning_before,
    7 * MinutesPerDay to Res.string.reminder_week_before,
)

@Composable
private fun LabelledRow(label: String, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun WhenRow(label: String, locale: LocaleInfo, date: LocalDate, minute: Int?, onDate: () -> Unit, onTime: () -> Unit) {
    LabelledRow(label) {
        FilledTonalButton(onDate) { Text(locale.mediumDate(date)) }
        if (minute != null) FilledTonalButton(onTime) { Text(locale.time(minute)) }
    }
}

@Composable
private fun <T> ChoiceRow(label: String, choices: List<Pair<T, String>>, selected: T, onChoose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    LabelledRow(label) {
        Box {
            FilledTonalButton({ open = true }) { Text(choices.first { it.first == selected }.second) }
            DropdownMenu(open, { open = false }) {
                choices.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
                        onClick = {
                            open = false
                            onChoose(value)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickDate(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDays() * MillisPerDay)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                picker.selectedDateMillis?.let { onPick(LocalDate.fromEpochDays(it.floorDiv(MillisPerDay))) }
                onDismiss()
            }) { Text(stringResource(Res.string.done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    ) { DatePicker(picker) }
}

private const val MillisPerDay = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickTime(initial: Int, locale: LocaleInfo, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val picker = rememberTimePickerState(initial / 60, initial % 60, locale.is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                onPick(picker.hour * 60 + picker.minute)
                onDismiss()
            }) { Text(stringResource(Res.string.done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
        text = { TimePicker(picker) },
    )
}

private enum class SeriesQuestion { Save, Delete }

@Composable
private fun AskSeriesScope(question: SeriesQuestion, onDismiss: () -> Unit, onAnswer: (SeriesScope) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (question == SeriesQuestion.Save) Res.string.series_save else Res.string.series_delete))
        },
        text = {
            Column {
                TextButton({ onAnswer(SeriesScope.This) }) { Text(stringResource(Res.string.series_this)) }
                TextButton({ onAnswer(SeriesScope.ThisAndFuture) }) { Text(stringResource(Res.string.series_future)) }
                TextButton({ onAnswer(SeriesScope.All) }) { Text(stringResource(Res.string.series_all)) }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
