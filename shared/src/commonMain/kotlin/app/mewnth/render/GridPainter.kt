package app.mewnth.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.mewnth.theme.LayoutKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

fun DrawScope.paintGrid(scene: MonthScene, metrics: GridMetrics, type: TypeCase) {
    paintWeekdays(scene, metrics, type)
    val grid = scene.grid
    for (day in 1..grid.dayCount) {
        val date = LocalDate(grid.month.year, grid.month.month, day)
        val rect = metrics.dayRect(grid, date)
        val isToday = date == scene.today
        val isWeekend = date.dayOfWeek in scene.locale.weekend
        val unit = min(rect.width, rect.height)

        if (isWeekend && scene.layout == LayoutKind.Postcard && !isToday) {
            tile(rect.center, unit * 0.84f, scene.style.weekend.copy(alpha = 0.16f))
        }
        if (date == scene.focus && !isToday) {
            drawCircle(scene.style.todayFill.copy(alpha = 0.20f), unit * 0.45f, rect.center)
        }
        if (isToday) todayMark(scene, rect.center, unit)

        val inkOnMark = isToday && scene.layout != LayoutKind.Card
        val color = when {
            inkOnMark -> scene.style.todayInk
            isToday -> scene.style.todayFill
            isWeekend -> scene.style.weekend
            else -> scene.style.ink
        }
        digits(type.layout(scene.locale.number(day), type.grid, metrics.digitSize), rect.center, metrics.digitSize, color)

        val marks = scene.marks[date] ?: 0
        if (marks > 0) {
            val markColor = if (inkOnMark && scene.layout == LayoutKind.Postcard) scene.style.todayInk else scene.style.accent
            eventMarks(scene.layout, marks, Offset(rect.center.x, rect.center.y + unit * 0.40f), unit, markColor)
        }
    }
    scene.stickers.forEach { (date, sticker) ->
        if (date.year == grid.month.year && date.month == grid.month.month) {
            paintSticker(sticker, metrics.dayRect(grid, date), besideDate = date == scene.today || date == scene.focus)
        }
    }
}

private fun DrawScope.paintWeekdays(scene: MonthScene, metrics: GridMetrics, type: TypeCase) {
    for (column in 0..6) {
        val day = scene.grid.weekday(column)
        val text = if (scene.layout == LayoutKind.Split) scene.locale.shortWeekday(day) else scene.locale.narrowWeekday(day)
        val layout = type.fit(text, type.grid, metrics.weekdaySize, metrics.cell.width * 0.92f)
        val color = if (day in scene.locale.weekend) scene.style.weekend else scene.style.ink
        val center = Offset(metrics.cellRect(column, 0).center.x, metrics.weekdayCenter)
        digits(layout, center, metrics.weekdaySize, color.copy(alpha = 0.86f))
    }
}

/** A sticker covers its date like a real one, except today's, which moves aside so the mark can be seen. */
private fun DrawScope.paintSticker(sticker: StickerOnDate, cell: Rect, besideDate: Boolean) {
    val unit = min(cell.width, cell.height)
    if (besideDate) {
        paintSticker(sticker, cell.center + Offset(unit * 0.42f, -unit * 0.36f), unit * 0.72f)
    } else {
        paintSticker(sticker, cell.center + Offset(unit * 0.08f, -unit * 0.06f), unit * 1.2f)
    }
}

fun DrawScope.paintSticker(sticker: StickerOnDate, center: Offset, side: Float) {
    rotate(sticker.tilt, center) { imageFit(sticker.image, Rect(center, side / 2)) }
}

private fun DrawScope.todayMark(scene: MonthScene, center: Offset, unit: Float) {
    val fill = scene.style.todayFill
    when (scene.layout) {
        LayoutKind.Card -> penRing(center, unit * 0.46f, fill, unit * 0.065f)
        LayoutKind.Postcard -> tile(center, unit * 0.88f, fill)
        LayoutKind.Stand -> catHead(center, unit * 0.44f, fill)
        LayoutKind.Split -> {
            drawCircle(scene.style.accent.copy(alpha = 0.55f), unit * 0.45f, center + Offset(unit * 0.06f, unit * 0.05f))
            drawCircle(fill, unit * 0.45f, center)
        }
        LayoutKind.Strip -> seedBlob(center, unit * 0.47f, fill)
    }
}

private fun DrawScope.eventMarks(layout: LayoutKind, count: Int, center: Offset, unit: Float, color: Color) {
    val shown = count.coerceAtMost(3)
    val step = unit * 0.15f
    val first = center.x - step * (shown - 1) / 2
    if (layout == LayoutKind.Card) {
        val half = unit * (0.10f + 0.05f * shown)
        val stroke = Path().apply {
            moveTo(center.x - half, center.y)
            quadraticTo(center.x - half * 0.3f, center.y - unit * 0.05f, center.x, center.y)
            quadraticTo(center.x + half * 0.4f, center.y + unit * 0.05f, center.x + half, center.y - unit * 0.02f)
        }
        drawPath(stroke, color, style = Stroke(unit * 0.055f, cap = StrokeCap.Round))
        return
    }
    repeat(shown) { index ->
        val at = Offset(first + index * step, center.y)
        when (layout) {
            LayoutKind.Stand -> paw(at, unit * 0.085f, color)
            LayoutKind.Split -> drawRect(color, at - Offset(unit, unit) * 0.045f, Size(unit, unit) * 0.09f)
            else -> drawCircle(color, unit * 0.05f, at)
        }
    }
}

private fun DrawScope.tile(center: Offset, side: Float, color: Color) =
    drawRoundRect(color, center - Offset(side, side) / 2f, Size(side, side), CornerRadius(side * 0.24f))

/** A pen circle whose ends miss each other, the way a date is ringed by hand. */
fun DrawScope.penRing(center: Offset, radius: Float, color: Color, width: Float) {
    val path = Path()
    val steps = 40
    for (i in 0..steps) {
        val turn = i / steps.toFloat()
        val angle = -1.1f + turn * 2.18f * PI.toFloat()
        val r = radius * (1.0f + 0.05f * sin(angle * 2 + 0.6f) + 0.10f * (turn - 0.5f))
        val x = center.x + r * 1.06f * cos(angle)
        val y = center.y + r * 0.98f * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.catHead(center: Offset, radius: Float, color: Color) {
    drawOval(
        color,
        Offset(center.x - radius * 1.04f, center.y - radius * 0.86f),
        Size(radius * 2.08f, radius * 1.84f),
    )
    for (side in listOf(-1f, 1f)) {
        val ear = Path().apply {
            moveTo(center.x + side * radius * 0.98f, center.y - radius * 0.10f)
            lineTo(center.x + side * radius * 0.90f, center.y - radius * 1.24f)
            lineTo(center.x + side * radius * 0.16f, center.y - radius * 0.76f)
            close()
        }
        drawPath(ear, color)
    }
}

fun DrawScope.paw(center: Offset, size: Float, color: Color) {
    drawCircle(color, size * 0.62f, center + Offset(0f, size * 0.32f))
    drawCircle(color, size * 0.30f, center + Offset(-size * 0.68f, -size * 0.28f))
    drawCircle(color, size * 0.32f, center + Offset(0f, -size * 0.62f))
    drawCircle(color, size * 0.30f, center + Offset(size * 0.68f, -size * 0.28f))
}

private fun DrawScope.seedBlob(center: Offset, radius: Float, color: Color) {
    val path = Path()
    val steps = 28
    for (i in 0 until steps) {
        val angle = i / steps.toFloat() * 2 * PI.toFloat()
        val r = radius * (1f + 0.06f * sin(angle * 3 + 1f))
        val x = center.x + r * cos(angle)
        val y = center.y + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

fun DrawScope.imageFit(image: androidx.compose.ui.graphics.ImageBitmap, bounds: Rect) {
    val scale = min(bounds.width / image.width, bounds.height / image.height)
    val size = Size(image.width * scale, image.height * scale)
    drawImage(
        image,
        dstOffset = IntOffset(
            (bounds.center.x - size.width / 2).roundToInt(),
            (bounds.center.y - size.height / 2).roundToInt(),
        ),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
    )
}

/** Fills [bounds], cropping whichever side is too long. */
fun DrawScope.imageCrop(image: androidx.compose.ui.graphics.ImageBitmap, bounds: Rect, verticalBias: Float = 0.5f) {
    val scale = maxOf(bounds.width / image.width, bounds.height / image.height)
    val width = (bounds.width / scale).roundToInt().coerceIn(1, image.width)
    val height = (bounds.height / scale).roundToInt().coerceIn(1, image.height)
    drawImage(
        image,
        srcOffset = IntOffset((image.width - width) / 2, ((image.height - height) * verticalBias).roundToInt()),
        srcSize = IntSize(width, height),
        dstOffset = IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()),
        dstSize = IntSize(bounds.width.roundToInt(), bounds.height.roundToInt()),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
    )
}

fun YearMonth.contains(date: LocalDate): Boolean = date.year == year && date.month == month
