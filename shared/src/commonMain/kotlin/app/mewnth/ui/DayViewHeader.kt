package app.mewnth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mewnth.data.ThemeLibrary
import app.mewnth.data.rememberImage
import app.mewnth.render.MonthScene
import app.mewnth.render.TypeCase
import app.mewnth.render.catHead
import app.mewnth.render.digits
import app.mewnth.render.imageFit
import app.mewnth.render.paintSticker
import app.mewnth.render.penRing
import app.mewnth.resources.Res
import app.mewnth.resources.back
import app.mewnth.resources.show_year
import app.mewnth.resources.stickers
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.ThemePack
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DayHeading(
    date: LocalDate,
    scene: MonthScene,
    type: TypeCase,
    pack: ThemePack,
    themes: ThemeLibrary,
    onBack: () -> Unit,
    onMonth: () -> Unit,
    onYear: () -> Unit,
    onStickers: () -> Unit,
    onPictureShown: () -> Unit,
    compact: Boolean,
    modifier: Modifier,
) {
    val ink = scene.style.ink
    val emphasis = scene.style.accent
    val height = if (compact) 54.dp else 80.dp
    BoxWithConstraints(modifier.height(height)) {
        val artWidth = minOf(maxWidth * 0.36f, height * 1.85f)
        val yearWidth = minOf(74.dp, maxWidth * 0.22f)
        val art by themes.rememberImage("${pack.id}/${scene.style.art}", with(LocalDensity.current) { artWidth.roundToPx() })
        if (art != null) LaunchedEffect(Unit) {
            withFrameNanos { }
            onPictureShown()
        }
        val sticker = scene.stickers[date]
        val label = "${stringResource(Res.string.stickers)}, ${scene.locale.longDate(date)}"
        val back = stringResource(Res.string.back)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(
                Modifier.width(48.dp).fillMaxHeight().clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = back },
            ) {
                val arrow = 6.dp.toPx()
                val direction = if (scene.rightToLeft) -1f else 1f
                val tip = center - Offset(direction * arrow / 2, 0f)
                for (side in listOf(-1, 1)) {
                    drawLine(ink, tip, tip + Offset(direction * arrow, side * arrow), 2.5.dp.toPx(), StrokeCap.Round)
                }
            }
            Canvas(
                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onMonth)
                    .semantics { contentDescription = scene.monthName },
            ) {
                val width = size.width.coerceAtLeast(1f)
                val name = if (width < 102.dp.toPx()) scene.locale.shortMonthName(scene.monthNumber) else scene.monthName
                val title = if (scene.layout == LayoutKind.Split) name.uppercase() else name
                val font = type.titleOf(scene)
                val full = (if (compact) 29.dp else 39.dp).toPx()
                val fitted = minOf(full, full * width / type.layout(title, font, full).size.width.coerceAtLeast(1))
                val layout = type.fit(title, font, fitted, width)
                digits(layout, center, fitted, emphasis)
            }
            Canvas(
                Modifier.width(yearWidth).fillMaxHeight()
                    .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.show_year), onClick = onYear)
                    .semantics { contentDescription = scene.year },
            ) {
                val scale = minOf(19.dp.toPx(), size.width * 0.27f)
                val year = type.fit(scene.year, type.grid, scale, size.width * 0.76f)
                digits(year, center, scale, ink)
            }
            Canvas(
                Modifier.width(artWidth).fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onStickers)
                    .semantics { contentDescription = label },
            ) {
                art?.let { imageFit(it, Rect(Offset.Zero, size).deflate(3.dp.toPx())) }
                if (sticker != null) {
                    val side = size.height * 0.68f
                    val x = if (scene.rightToLeft) side / 2 else size.width - side / 2
                    paintSticker(sticker, Offset(x, size.height - side / 2), side)
                }
            }
        }
    }
}

@Composable
internal fun DayWeek(
    date: LocalDate,
    today: LocalDate,
    scene: MonthScene,
    type: TypeCase,
    onDayClick: (LocalDate) -> Unit,
    onStep: (Int) -> Unit,
    compact: Boolean,
) {
    val locale = scene.locale
    val words = pageWords()
    val column = scene.grid.column(date.day)
    Row(Modifier.fillMaxWidth().height(if (compact) 52.dp else 72.dp).padding(horizontal = 5.dp)) {
        repeat(7) { slot ->
            val day = date.plus(slot - column, DateTimeUnit.DAY)
            val focused = date == day
            val isToday = today == day
            val count = scene.marks[day] ?: 0
            val label = words.day(locale.longDate(day), count, isToday)
            val weekday = locale.shortWeekday(day.dayOfWeek)
            val number = locale.number(day.day)
            val ink = if (day.dayOfWeek in locale.weekend) scene.style.weekend else scene.style.ink
            Canvas(
                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { onDayClick(day) }
                    .semantics {
                        selected = focused
                        contentDescription = label
                        if (focused) customActions = listOf(-1, 1).map { step ->
                            CustomAccessibilityAction(locale.longDate(date.plus(step, DateTimeUnit.DAY))) { onStep(step); true }
                        }
                    },
            ) {
                val radius = minOf(size.width * 0.39f, size.height * 0.255f)
                val at = Offset(center.x, size.height * 0.58f)
                val small = minOf(14.dp.toPx(), size.height * 0.22f)
                val dayName = type.fit(weekday, type.grid, small, size.width * 0.92f)
                digits(dayName, Offset(center.x, size.height * 0.145f), small, ink)
                if (focused) selection(scene, at, radius)
                if (isToday && !focused) penRing(at, radius * 0.93f, scene.style.todayFill, 1.7.dp.toPx())
                val digitSize = radius * 1.16f
                val color = if (focused) scene.style.todayInk else ink
                digits(type.layout(number, type.grid, digitSize), at, digitSize, color)
                if (count > 0) drawCircle(ink, 1.8.dp.toPx(), Offset(center.x, size.height * 0.91f))
            }
        }
    }
}

private fun DrawScope.selection(scene: MonthScene, at: Offset, radius: Float) {
    val color = scene.style.todayFill
    when (scene.layout) {
        LayoutKind.Stand -> catHead(at, radius, color)
        LayoutKind.Card -> {
            drawCircle(color, radius * 0.91f, at)
            penRing(at, radius, color, 1.6.dp.toPx())
        }
        else -> drawCircle(color, radius, at)
    }
}
