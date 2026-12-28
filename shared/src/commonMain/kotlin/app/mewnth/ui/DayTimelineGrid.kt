package app.mewnth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.model.MinutesPerDay
import app.mewnth.model.Occurrence
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.TypeCase
import app.mewnth.render.contrast
import app.mewnth.render.digits
import app.mewnth.resources.Res
import app.mewnth.resources.a11y_event_count
import app.mewnth.resources.all_day
import app.mewnth.resources.close
import app.mewnth.resources.day_empty
import app.mewnth.resources.new_event
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun DayTimelineGrid(
    date: LocalDate,
    timeline: DayTimeline,
    locale: LocaleInfo,
    type: TypeCase,
    now: Int?,
    onOpen: (Occurrence) -> Unit,
    onAdd: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val paper = colors.surfaceContainerLowest
    val ink = colors.onSurface
    val accent = colors.primary.readableOver(paper, ink)
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    val add = stringResource(Res.string.new_event)
    val allDay = stringResource(Res.string.all_day)
    BoxWithConstraints(Modifier.fillMaxSize().background(paper)) {
        val gutter = minOf(maxWidth * 0.32f, (if (locale.is24Hour) 65.dp else 82.dp) * scale)
        val hour = (if (maxHeight < 370.dp) 68.dp else 78.dp) * scale
        val rowHeight = minOf(56.dp * scale, maxHeight * 0.42f)
        val available = (maxWidth - gutter - 16.dp).coerceAtLeast(1.dp)
        val limit = if (timeline.allDay.size > 1) available * 0.8f else available
        Column {
            if (timeline.allDay.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(gutter), contentAlignment = Alignment.Center) {
                        Text(allDay, style = MaterialTheme.typography.labelMedium, color = ink)
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        items(timeline.allDay) { event ->
                            val height = (rowHeight - 10.dp).coerceAtLeast(1.dp)
                            EventLabel(event, allDay, accent, Modifier.widthIn(max = limit).height(height), onOpen)
                        }
                    }
                }
            } else if (timeline.bands.isEmpty()) {
                Row(
                    Modifier.fillMaxWidth().height(rowHeight).clickable(role = Role.Button, onClickLabel = add) {
                        val next = now?.let { (it / SlotMinutes + 1) * SlotMinutes } ?: 9 * 60
                        onAdd(minOf(next, MinutesPerDay - SlotMinutes))
                    }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Add, add, tint = accent)
                    Text(stringResource(Res.string.day_empty), color = ink, style = MaterialTheme.typography.bodyLarge)
                }
            }
            HourGrid(date, timeline.bands, locale, type, now, hour, gutter, accent, onOpen, onAdd)
        }
    }
}

@Composable
private fun HourGrid(
    date: LocalDate,
    bands: List<DayBand>,
    locale: LocaleInfo,
    type: TypeCase,
    now: Int?,
    hour: Dp,
    gutter: Dp,
    accent: Color,
    onOpen: (Occurrence) -> Unit,
    onAdd: (Int) -> Unit,
) {
    val slots = remember(locale) { List(MinutesPerDay / SlotMinutes) { locale.time(it * SlotMinutes) } }
    val colors = MaterialTheme.colorScheme
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    val add = stringResource(Res.string.new_event)
    val pad = 20.dp * scale
    fun y(minute: Int) = pad + hour * (minute / 60f)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val anchor = now ?: bands.firstOrNull()?.blocks?.first()?.start ?: 9 * 60
        val lead = if (now != null) maxHeight * 0.34f else minOf(maxHeight * 0.2f, hour)
        val start = if (maxHeight < hour * 2) y(anchor) - lead
        else hour * ((anchor / 60f - lead / hour) * 2).roundToInt() / 2
        val initial = with(LocalDensity.current) { start.roundToPx().coerceAtLeast(0) }
        val opening = remember { initial }
        val scroll = rememberScrollState(opening)
        LaunchedEffect(bands.isEmpty()) {
            if (now == null && bands.isNotEmpty() && scroll.value == opening && !scroll.isScrollInProgress) {
                scroll.scrollTo(initial)
            }
        }
        val width = (maxWidth - gutter - 10.dp).coerceAtLeast(1.dp)
        val capacity = (width / (92.dp * scale)).toInt().coerceAtLeast(2)
        val end = maxOf(MinutesPerDay, bands.lastOrNull()?.bottom ?: 0)
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(y(end) + pad)) {
                val nowLabel = now?.let(locale::time)
                Canvas(Modifier.matchParentSize()) {
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    fun x(fromStart: Float) = if (rtl) size.width - fromStart else fromStart
                    val edge = gutter.toPx()
                    val font = 13.dp.toPx() * scale
                    val line = colors.onSurface.copy(alpha = 0.17f)
                    for (h in 0..24) {
                        val top = y(h * 60).toPx()
                        drawLine(line, Offset(x(edge), top), Offset(x(size.width), top), 1.dp.toPx())
                        if (h == 24) break
                        val half = top + hour.toPx() / 2
                        drawLine(line, Offset(x(edge), half), Offset(x(edge + 12.dp.toPx()), half), 1.dp.toPx())
                        if (now != null && abs(now - h * 60) < 18) continue
                        val label = type.fit(slots[h * 2], type.grid, font, edge * 0.84f)
                        digits(label, Offset(x(edge / 2), top), font, colors.onSurface)
                    }
                    if (now != null && nowLabel != null) {
                        val at = y(now).toPx()
                        val label = type.fit(nowLabel, type.grid, font, edge * 0.76f)
                        val center = Offset(x(edge / 2), at)
                        val chip = Size(edge * 0.9f, font * 1.8f)
                        drawRoundRect(accent, center - Offset(chip.width / 2, chip.height / 2), chip, CornerRadius(font))
                        digits(label, center, font, colors.surfaceContainerLowest)
                        drawCircle(accent, 4.dp.toPx(), Offset(x(edge), at))
                        drawLine(accent, Offset(x(edge), at), Offset(x(size.width), at), 1.7.dp.toPx())
                    }
                }
                if (now != null && nowLabel != null) {
                    Spacer(Modifier.offset(y = y(now) - pad).width(gutter).height(pad * 2).semantics { contentDescription = nowLabel })
                }
                slots.forEachIndexed { index, time ->
                    val minute = index * SlotMinutes
                    Spacer(
                        Modifier.offset(y = y(minute)).height(hour / 2).fillMaxWidth()
                            .clickable(role = Role.Button) { onAdd(minute) }
                            .semantics { contentDescription = "$add, $time" },
                    )
                }
                bands.forEach { band ->
                    val lane = width / minOf(capacity, band.columns)
                    val shown = if (band.columns > capacity) capacity - 1 else band.columns
                    fun place(column: Int, top: Dp, height: Dp) = Modifier.offset(gutter + 5.dp + lane * column, top)
                        .width((lane - 4.dp).coerceAtLeast(1.dp)).height(height)
                    for (block in band.blocks) {
                        if (block.column >= shown) continue
                        val top = y(block.start) + 1.dp
                        val height = y(block.bottom) - top - 2.dp
                        EventLabel(
                            block.event, block.timeRange(date, locale), accent, place(block.column, top, height), onOpen,
                            showTime = height >= 50.dp * scale,
                            showNote = height >= 74.dp * scale,
                            inlineTime = lane >= 200.dp * scale,
                            labelModifier = Modifier.keepLabelVisible(scroll, top),
                        )
                    }
                    if (shown < band.columns) {
                        val rest = band.blocks.filter { it.column >= shown }
                        val top = y(rest.first().start) + 1.dp
                        val height = y(rest.maxOf { it.bottom }) - top - 2.dp
                        MoreEvents(
                            date, rest, locale, accent, place(shown, top, height),
                            Modifier.keepLabelVisible(scroll, top), onOpen,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreEvents(
    date: LocalDate,
    blocks: List<DayBlock>,
    locale: LocaleInfo,
    accent: Color,
    modifier: Modifier,
    labelModifier: Modifier,
    onOpen: (Occurrence) -> Unit,
) {
    var expanded by remember(blocks) { mutableStateOf(false) }
    val count = locale.number(blocks.size)
    val label = stringResource(Res.string.a11y_event_count).replace("#", count)
    Box(
        modifier.clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(role = Role.Button) { expanded = true }
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            "+$count", labelModifier.padding(4.dp),
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
    if (expanded) AlertDialog(
        onDismissRequest = { expanded = false },
        title = { Text(locale.longDate(date)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(blocks) { block ->
                    EventLabel(
                        block.event, block.timeRange(date, locale), accent, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        onOpen = {
                            expanded = false
                            onOpen(it)
                        },
                        showTime = true,
                    )
                }
            }
        },
        confirmButton = { TextButton({ expanded = false }) { Text(stringResource(Res.string.close)) } },
    )
}

private fun DayBlock.timeRange(date: LocalDate, locale: LocaleInfo): String {
    fun time(day: LocalDate, minute: Int): String = if (day == date) locale.time(minute)
    else "${locale.shortWeekday(day.dayOfWeek)} ${locale.time(minute)}"
    val from = time(event.startDate, event.startMinute ?: start)
    val to = event.endMinute?.let { time(event.finishDate, it) }
    return if (to == null || to == from) from else "$from – $to"
}

private fun Modifier.keepLabelVisible(scroll: ScrollState, top: Dp) = layout { measurable, constraints ->
    val label = measurable.measure(constraints)
    layout(label.width, label.height) {
        val y = (scroll.value - top.roundToPx()).coerceIn(0, constraints.maxHeight - label.height)
        label.placeRelative(0, y)
    }
}

private fun Color.readableOver(paper: Color, ink: Color) =
    if (contrast(this, paper) >= 4.5f) this else lerp(this, ink, 0.65f)

@Composable
private fun EventLabel(
    event: Occurrence,
    time: String,
    accent: Color,
    modifier: Modifier,
    onOpen: (Occurrence) -> Unit,
    showTime: Boolean = false,
    showNote: Boolean = false,
    inlineTime: Boolean = false,
    labelModifier: Modifier = Modifier,
) {
    val paper = MaterialTheme.colorScheme.surfaceContainerLowest
    val ink = MaterialTheme.colorScheme.onSurface
    val tint = event.color?.let { Color(it).copy(alpha = 1f) } ?: accent
    val fill = lerp(paper, tint, 0.15f)
    val title = event.displayTitle()
    val calendar = (event.source as? Occurrence.Source.Device)?.calendarName
    val detail = listOfNotNull(calendar, event.note).filter { it.isNotBlank() }.joinToString(" · ")
    Row(
        modifier.clip(MaterialTheme.shapes.extraSmall).background(fill)
            .clickable(role = Role.Button) { onOpen(event) }
            .clearAndSetSemantics { contentDescription = listOf(title, time, detail).filter { it.isNotBlank() }.joinToString(", ") },
    ) {
        Spacer(Modifier.width(4.dp).fillMaxHeight().background(tint.readableOver(fill, ink)))
        Column(
            Modifier.padding(horizontal = 9.dp)
                .then(if (showTime) labelModifier.padding(top = 4.dp) else Modifier.align(Alignment.CenterVertically)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge,
                    color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (inlineTime && !showTime) {
                    Text(time, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1)
                }
            }
            if (showTime) {
                Text(time, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (showNote && detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
