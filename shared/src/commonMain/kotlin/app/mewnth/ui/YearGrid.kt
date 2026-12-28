package app.mewnth.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.model.MonthGrid
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.Anchor
import app.mewnth.render.GridMetrics
import app.mewnth.render.TypeCase
import app.mewnth.render.contrast
import app.mewnth.render.digits
import app.mewnth.render.letter
import app.mewnth.render.penRing
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.MonthStyle
import app.mewnth.theme.ThemePack
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.YearMonth
import kotlinx.datetime.number

internal class YearLayout(width: Dp, height: Dp, fontScale: Float) {
    private val scale = fontScale.coerceAtLeast(1f)
    private val across = (width / (110.dp * (1f + (scale - 1f) * 0.75f))).toInt()
    val columns = when {
        across >= 6 && width > height -> 6
        across >= 4 && width * 1.5f > height -> 4
        else -> across.coerceIn(1, 3)
    }
    val header = (height * 0.12f).coerceIn(52.dp, 100.dp)
    private val columnWidth = width / columns
    private val viewport = height - header
    private val available = viewport / (12 / columns)
    val rowHeight = if (available >= 120.dp * scale) {
        available.coerceAtMost(columnWidth * 1.55f)
    } else {
        minOf(columnWidth * 1.18f, viewport.coerceAtLeast(120.dp))
    }
}

internal class YearGrid(val locale: LocaleInfo, year: Int, weekStart: DayOfWeek) {
    val months = List(12) { MonthGrid(YearMonth(year, it + 1), weekStart) }
    val title = locale.number(year)
    val previous = locale.number(year - 1)
    val next = locale.number(year + 1)
    val names = (1..12).map(locale::monthName)
    val shortNames = (1..12).map(locale::shortMonthName)
    val dates = (1..31).map { locale.number(it) }
    val weekdays = DayOfWeek.entries.associateWith(locale::narrowWeekday)
    val weekend = locale.weekend
}

internal fun miniMonthGrid(size: Size, rightToLeft: Boolean): GridMetrics {
    val side = size.width * 0.05f
    val title = size.height * 0.21f
    val cell = Size((size.width - 2 * side) / 7, (size.height - title - size.minDimension * 0.05f) / 7)
    val digit = minOf(cell.width * 0.70f, cell.height * 0.76f)
    return GridMetrics(
        left = side,
        top = title + cell.height,
        cell = cell,
        weekdayCenter = title + cell.height * 0.42f,
        digitSize = digit,
        weekdaySize = digit * 0.86f,
        rightToLeft = rightToLeft,
    )
}

internal class YearPaper(val pack: ThemePack, page: MonthStyle) {
    val cover = if (pack.layout == LayoutKind.Stand) page.backdrop else page.paper
    val titleInk = if (contrast(page.accent, cover) >= 4.5f) page.accent else page.ink
    val sheet = when (pack.layout) {
        LayoutKind.Postcard, LayoutKind.Stand -> page.paper
        else -> Color(0xFFFFFBF2)
    }
    val ink = pack.months.maxBy { contrast(it.ink, sheet) }.ink

    fun onSheet(color: Color, style: MonthStyle): Color = when {
        contrast(color, sheet) >= 4.5f -> color
        contrast(style.paper, sheet) >= 4.5f -> style.paper
        else -> ink
    }
}

internal fun DrawScope.paintMiniMonth(
    grid: MonthGrid,
    year: YearGrid,
    type: TypeCase,
    paper: YearPaper,
    today: Int?,
    focus: Int?,
) {
    if (size.isEmpty()) return
    val metrics = miniMonthGrid(size, layoutDirection == LayoutDirection.Rtl)
    val layout = paper.pack.layout
    val style = paper.pack.style(grid.month)
    val index = grid.month.month.number - 1
    fun title(name: String) = if (layout == LayoutKind.Split) name.uppercase() else name
    val titleHeight = metrics.top - metrics.cell.height
    val name = title(year.names[index])
    val full = type.layout(name, type.title, titleHeight * 0.60f)
    val text = if (full.size.width <= size.width * 1.08f) name else title(year.shortNames[index])
    val heading = type.fit(text, type.title, titleHeight * 0.60f, size.width * 0.82f)
    val middle = Offset(center.x, titleHeight * 0.53f)
    val stroke = titleHeight * 0.76f
    val half = minOf(heading.size.width / 2f + size.width * 0.04f, size.width * 0.47f - stroke / 2)
    when (layout) {
        LayoutKind.Card -> drawLine(
            style.paper,
            middle - Offset(half, -titleHeight * 0.08f),
            middle + Offset(half, titleHeight * 0.02f),
            stroke,
            StrokeCap.Round,
        )
        LayoutKind.Split, LayoutKind.Strip -> drawRoundRect(
            style.paper,
            middle - Offset(half + stroke / 2, stroke / 2),
            Size(half * 2 + stroke, stroke),
            CornerRadius(if (layout == LayoutKind.Strip) titleHeight * 0.25f else 0f),
        )
        else -> Unit
    }
    letter(heading, middle.x, middle.y + heading.firstBaseline - heading.size.height / 2f, style.accent, Anchor.Center)

    val weekend = paper.onSheet(style.weekend, style)
    val mark = paper.onSheet(style.todayFill, style)
    for (column in 0..6) {
        val weekday = grid.weekday(column)
        val color = if (weekday in year.weekend) weekend else paper.ink
        val glyph = type.fit(year.weekdays.getValue(weekday), type.grid, metrics.weekdaySize, metrics.cell.width * 0.94f)
        val at = Offset(metrics.cellRect(column, 0).center.x, metrics.weekdayCenter)
        digits(glyph, at, metrics.weekdaySize, color)
    }
    for (day in 1..grid.dayCount) {
        val column = grid.column(day)
        val at = metrics.cellRect(column, grid.row(day)).center
        val unit = metrics.cell.minDimension
        val marked = day == today || day == focus
        if (day == today) drawCircle(mark, unit * 0.47f, at)
        else if (day == focus) penRing(at, unit * 0.45f, mark, unit * 0.08f)
        val color = when {
            day == today -> paper.sheet
            grid.weekday(column) in year.weekend -> weekend
            else -> paper.ink
        }
        val fontSize = if (marked) unit * 0.60f else metrics.digitSize
        val glyph = type.fit(year.dates[day - 1], type.grid, fontSize, metrics.cell.width * 0.89f)
        digits(glyph, at, fontSize, color)
    }
}
