package app.mewnth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.mewnth.platform.DeviceCalendar
import app.mewnth.platform.LocaleInfo
import app.mewnth.resources.Res
import app.mewnth.resources.device_calendars
import app.mewnth.resources.device_calendars_denied
import app.mewnth.resources.device_calendars_detail
import app.mewnth.resources.device_calendars_none
import app.mewnth.resources.settings
import app.mewnth.resources.week_start
import app.mewnth.resources.week_start_auto
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(state: CalendarState, locale: LocaleInfo) {
    val app = state.app
    val scope = rememberCoroutineScope()
    val settings by app.settings.state.collectAsState()
    var denied by remember { mutableStateOf(false) }
    var calendars by remember { mutableStateOf<List<DeviceCalendar>?>(null) }
    LaunchedEffect(settings.showDeviceCalendars) {
        calendars = if (settings.showDeviceCalendars && app.platform.deviceCalendars.isAllowed()) {
            app.platform.deviceCalendars.calendars()
        } else {
            null
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Text(stringResource(Res.string.settings), style = MaterialTheme.typography.headlineSmall)

        Text(
            stringResource(Res.string.week_start),
            Modifier.padding(top = 20.dp, bottom = 4.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val options = listOf(null, DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)
            options.forEach { day ->
                FilterChip(
                    selected = settings.weekStart == day,
                    onClick = { app.settings.setWeekStart(day) },
                    label = { Text(day?.let(locale::shortWeekday) ?: stringResource(Res.string.week_start_auto)) },
                )
            }
        }

        ToggleRow(
            title = stringResource(Res.string.device_calendars),
            detail = stringResource(if (denied) Res.string.device_calendars_denied else Res.string.device_calendars_detail),
            checked = settings.showDeviceCalendars,
            modifier = Modifier.padding(top = 16.dp),
        ) { on ->
            scope.launch {
                val allowed = !on || app.platform.deviceCalendars.isAllowed() || app.platform.deviceCalendars.requestAccess()
                denied = !allowed
                app.settings.setShowDeviceCalendars(on && allowed)
            }
        }
        calendars?.let { found ->
            if (found.isEmpty()) {
                Text(
                    stringResource(Res.string.device_calendars_none),
                    Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            found.forEach { calendar ->
                ToggleRow(
                    title = calendar.name,
                    detail = calendar.account,
                    checked = calendar.id !in settings.hiddenCalendars,
                    dot = Color(calendar.color),
                ) { app.settings.setCalendarHidden(calendar.id, !it) }
            }
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    detail: String?,
    checked: Boolean,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier.fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dot?.let { Box(Modifier.size(12.dp).background(it, CircleShape)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (!detail.isNullOrEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked, onCheckedChange = null)
    }
}
