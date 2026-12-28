package app.mewnth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mewnth.data.PlacedSticker
import app.mewnth.model.Occurrence
import app.mewnth.ownOccurrences
import app.mewnth.platform.LocaleInfo
import app.mewnth.resources.Res
import app.mewnth.resources.all_day
import app.mewnth.resources.day_empty
import app.mewnth.resources.new_event
import app.mewnth.resources.remove_sticker
import app.mewnth.resources.stickers
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

@Composable
fun DaySheet(state: CalendarState, pack: ThemePack, locale: LocaleInfo, date: LocalDate) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val contents by state.app.events.contents.collectAsState()
    var device by remember(date) { mutableStateOf(emptyList<Occurrence>()) }
    LaunchedEffect(date) { device = state.app.deviceOccurrences(date, date) }
    val occurrences = remember(date, contents.events, device) {
        (contents.ownOccurrences(date, date) + device).sortedWith(Occurrence.dayOrder)
    }
    val sticker = contents.stickers[date]
    val colors = MaterialTheme.colorScheme

    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(locale.number(date.day), style = MaterialTheme.typography.displayLarge, color = colors.primary)
                Text(locale.longDate(date), style = MaterialTheme.typography.titleMedium)
            }
            if (sticker != null) StickerImage(sticker.image, state.app.themes, Modifier.size(96.dp))
        }

        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (occurrences.isEmpty()) {
                Text(
                    stringResource(Res.string.day_empty),
                    Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
            }
            occurrences.forEach { occurrence ->
                val own = occurrence.source is Occurrence.Source.Mewnth
                OccurrenceRow(occurrence, date, locale, if (own) ({ state.sheet = Sheet.Editor(date, occurrence) }) else null)
            }
        }

        Button({ state.sheet = Sheet.Editor(date) }, Modifier.padding(horizontal = 24.dp).fillMaxWidth().heightIn(min = 50.dp)) {
            Text(stringResource(Res.string.new_event))
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.stickers), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (sticker != null) {
                TextButton({ scope.launch { state.app.events.removeSticker(date) } }) {
                    Text(stringResource(Res.string.remove_sticker))
                }
            }
        }
        val stickers = remember(pack.id) { state.app.themes.stickers(pack) }
        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(stickers, key = { it }) { image ->
                val chosen = sticker?.image == image
                StickerImage(
                    image,
                    state.app.themes,
                    Modifier.size(66.dp)
                        .clip(MaterialTheme.shapes.small)
                        .border(2.dp, if (chosen) colors.primary else Color.Transparent, MaterialTheme.shapes.small)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            scope.launch {
                                state.app.events.placeSticker(PlacedSticker(date, image, Random.nextInt(-12, 13).toFloat()))
                            }
                        }
                        .semantics { contentDescription = stickerName(image) }
                        .padding(4.dp),
                )
            }
        }
    }
}

@Composable
private fun OccurrenceRow(occurrence: Occurrence, date: LocalDate, locale: LocaleInfo, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainerLowest)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).background(occurrence.color?.let(::Color) ?: colors.primary, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(occurrence.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val from = (occurrence.source as? Occurrence.Source.Device)?.calendarName
            val detail = listOfNotNull(occurrence.note.takeIf { it.isNotBlank() }, from).joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(Modifier.widthIn(max = 120.dp), horizontalAlignment = Alignment.End) {
            val start = occurrence.startMinute.takeIf { occurrence.startDate == date }
            val end = occurrence.endMinute.takeIf { occurrence.endDate == date }
            if (start == null && end == null) {
                Text(stringResource(Res.string.all_day), style = MaterialTheme.typography.labelLarge)
            } else {
                start?.let { Text(locale.time(it), style = MaterialTheme.typography.labelLarge) }
                end?.let {
                    Text(
                        (if (start == null) "– " else "") + locale.time(it),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
