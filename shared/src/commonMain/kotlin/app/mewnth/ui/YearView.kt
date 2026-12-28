package app.mewnth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.data.ThemeLibrary
import app.mewnth.data.rememberImage
import app.mewnth.model.MonthGrid
import app.mewnth.model.yearMonth
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.Anchor
import app.mewnth.render.StickerOnDate
import app.mewnth.render.TypeCase
import app.mewnth.render.letter
import app.mewnth.render.paintGrain
import app.mewnth.render.paintSticker
import app.mewnth.resources.Res
import app.mewnth.resources.a11y_today
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.ThemePack
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

@Composable
fun YearView(
    focus: LocalDate,
    today: LocalDate,
    pack: ThemePack,
    themes: ThemeLibrary,
    locale: LocaleInfo,
    weekStart: DayOfWeek,
    onMonthClick: (YearMonth) -> Unit,
    onYearStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    margins: PaddingValues = WindowInsets.safeDrawing.asPaddingValues(),
) {
    val page = pack.style(focus.yearMonth)
    val paper = remember(pack, page) { YearPaper(pack, page) }
    val type = rememberTypeCase(themes, pack)
    val year = remember(locale, focus.year, weekStart) { YearGrid(locale, focus.year, weekStart) }
    val direction = LocalLayoutDirection.current
    val step by rememberUpdatedState(onYearStep)
    BoxWithConstraints(modifier.fillMaxSize().background(paper.cover).padding(margins)) {
        if (maxWidth < 1.dp || maxHeight < 1.dp) return@BoxWithConstraints
        val density = LocalDensity.current
        val layout = YearLayout(maxWidth, maxHeight, density.fontScale)
        val row = with(density) { layout.rowHeight.roundToPx() }
        val viewport = with(density) { (maxHeight - layout.header).roundToPx() }
        val selectedRow = (focus.month.number - 1) / layout.columns
        val offset = (selectedRow * row - (viewport - row) / 2).coerceAtLeast(0)
        val scroll = rememberScrollState(initial = offset)
        LaunchedEffect(focus.month, offset) { scroll.scrollTo(offset) }
        Column(
            Modifier.fillMaxSize().pointerInput(direction) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onHorizontalDrag = { _, delta -> drag += delta },
                    onDragEnd = {
                        if (abs(drag) > minOf(size.width * 0.18f, 96.dp.toPx())) {
                            step(if ((drag < 0f) == (direction == LayoutDirection.Ltr)) 1 else -1)
                        }
                    },
                )
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().height(layout.header).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YearArrow(year.previous, page.ink, previous = true) { onYearStep(-1) }
                YearHeading(year.title, paper, themes, type, Modifier.weight(1f).fillMaxHeight())
                YearArrow(year.next, page.ink, previous = false) { onYearStep(1) }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().background(paper.sheet)
                    .drawBehind { if (pack.layout == LayoutKind.Split) paintGrain(size) }
                    .verticalScroll(scroll).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                for (line in year.months.chunked(layout.columns)) {
                    Row(Modifier.fillMaxWidth().height(layout.rowHeight)) {
                        for (grid in line) {
                            YearMonthButton(grid, year, paper, type, focus, today, onMonthClick, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearMonthButton(
    grid: MonthGrid,
    year: YearGrid,
    paper: YearPaper,
    type: TypeCase,
    focus: LocalDate,
    today: LocalDate,
    onMonthClick: (YearMonth) -> Unit,
    modifier: Modifier,
) {
    val month = grid.month
    val style = paper.pack.style(month)
    val chosen = focus.takeIf { it.yearMonth == month }
    val now = today.takeIf { it.yearMonth == month }
    val todayLabel = if (now != null) stringResource(Res.string.a11y_today) else null
    val description = remember(chosen, now, year, todayLabel) {
        listOfNotNull(
            chosen?.takeUnless { it == now }?.let(year.locale::longDate),
            now?.let { "$todayLabel, ${year.locale.longDate(it)}" },
        ).joinToString(". ")
    }
    val shape = RoundedCornerShape(if (paper.pack.layout == LayoutKind.Split) 2.dp else 12.dp)
    val border = if (chosen == null) Modifier else Modifier.border(1.5.dp, paper.onSheet(style.todayFill, style), shape)
    Canvas(
        modifier.fillMaxHeight().padding(2.dp).clip(shape).then(border)
            .clickable(role = Role.Button) { onMonthClick(month) }
            .semantics {
                contentDescription = "${year.names[month.month.number - 1]} ${year.title}"
                if (chosen != null) selected = true
                if (description.isNotEmpty()) stateDescription = description
            },
    ) {
        paintMiniMonth(grid, year, type, paper, now?.day, chosen?.day)
    }
}

@Composable
private fun YearHeading(
    year: String,
    paper: YearPaper,
    themes: ThemeLibrary,
    type: TypeCase,
    modifier: Modifier,
) {
    val pack = paper.pack
    val companion = when (pack.layout) {
        LayoutKind.Postcard, LayoutKind.Stand -> 2
        LayoutKind.Split -> 8
        else -> 1
    }
    val first by themes.rememberImage(pack.stickers.firstOrNull()?.let { "${pack.id}/$it" }, 160)
    val second by themes.rememberImage(pack.stickers.getOrNull(companion)?.let { "${pack.id}/$it" }, 160)
    Canvas(
        modifier.semantics {
            heading()
            contentDescription = year
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        if (size.width <= 0f) return@Canvas
        val side = minOf(size.height * 0.84f, size.width * 0.23f)
        val title = type.fit(year, type.title, size.height * 0.67f, size.width - side * 2.4f)
        val gap = Offset((title.size.width + side) / 2 + side * 0.18f, 0f)
        first?.let { paintSticker(StickerOnDate(it, -9f), center - gap, side) }
        second?.let { paintSticker(StickerOnDate(it, 9f), center + gap, side) }
        letter(title, center.x, center.y + title.firstBaseline - title.size.height / 2f, paper.titleInk, Anchor.Center)
    }
}

@Composable
private fun YearArrow(year: String, ink: Color, previous: Boolean, onClick: () -> Unit) {
    Canvas(
        Modifier.size(50.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = year },
    ) {
        val left = previous == (layoutDirection == LayoutDirection.Ltr)
        val x = if (left) -4.dp.toPx() else 4.dp.toPx()
        val tip = center + Offset(x, 0f)
        val y = 8.dp.toPx()
        drawLine(ink, center + Offset(-x, -y), tip, 2.5.dp.toPx(), StrokeCap.Round)
        drawLine(ink, center + Offset(-x, y), tip, 2.5.dp.toPx(), StrokeCap.Round)
    }
}
