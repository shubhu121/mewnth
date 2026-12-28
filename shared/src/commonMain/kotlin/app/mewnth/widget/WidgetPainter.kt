package app.mewnth.widget

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.model.Occurrence
import app.mewnth.render.Anchor
import app.mewnth.render.GridMetrics
import app.mewnth.render.MonthScene
import app.mewnth.render.TypeCase
import app.mewnth.render.contrast
import app.mewnth.render.imageCrop
import app.mewnth.render.imageFit
import app.mewnth.render.letter
import app.mewnth.render.paintGrain
import app.mewnth.render.paintGrid
import app.mewnth.render.paintSticker
import app.mewnth.render.penRing
import app.mewnth.theme.LayoutKind
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

enum class WidgetKind { Today, Upcoming, Month }

data class WidgetContent(
    val scene: MonthScene,
    val today: LocalDate,
    val upcoming: List<Occurrence>,
    val tomorrow: String,
    val allDay: String,
    val nothing: String,
)

/**
 * Draws a widget as one picture. Android widgets cannot use an app's own fonts, so lettering has to be drawn, and
 * drawing it with the art keeps each widget to a single bitmap. [density] is pixels per dp of that bitmap.
 */
class WidgetPainter(
    private val content: WidgetContent,
    private val art: ImageBitmap,
    private val type: TypeCase,
    private val density: Density,
) {
    private val scene = content.scene
    private val style = scene.style
    private val dp = density.density

    fun paint(kind: WidgetKind, size: Size): ImageBitmap {
        val bitmap = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), size) {
            when (kind) {
                WidgetKind.Today -> today(size)
                WidgetKind.Upcoming -> upcoming()
                WidgetKind.Month -> month()
            }
        }
        return bitmap
    }

    /** The rows of the upcoming list, in the bitmap's pixels, so a tap can open the right day. */
    fun rows(size: Size): List<Rect> {
        val list = listArea(size)
        val height = 38 * dp
        val count = (list.height / height).toInt().coerceIn(1, 6)
        return List(minOf(count, content.upcoming.size)) { Rect(Offset(list.left, list.top + it * height), Size(list.width, height)) }
    }

    fun monthGrid(size: Size): GridMetrics {
        val area = datesArea(size)
        val header = area.height * 0.115f
        val cell = Size(area.width / 7, (area.height - header) / maxOf(5, scene.grid.rows))
        val unit = minOf(cell.width, cell.height)
        return GridMetrics(
            left = area.left,
            top = area.top + header,
            cell = cell,
            weekdayCenter = area.top + header * 0.45f,
            digitSize = unit * 0.56f,
            weekdaySize = minOf(unit * 0.42f, header * 0.8f),
            rightToLeft = scene.rightToLeft,
        )
    }

    private fun isWide(size: Size) = size.width > size.height * 1.25f

    private fun DrawScope.today(size: Size) {
        val u = minOf(size.width, size.height) / 100
        val number = scene.locale.number(content.today.day)
        val weekday = scene.locale.shortWeekday(content.today.dayOfWeek)
        val month = scene.locale.shortMonthName(scene.monthNumber)
        val right = size.width
        val bottom = size.height
        when (scene.layout) {
            LayoutKind.Card -> {
                drawRect(style.paper, size = size)
                imageFit(art, Rect(4 * u, 5 * u, right - 4 * u, bottom - 41 * u))
                val digits = type.layout(number, type.title, 36 * u)
                val center = Offset(12 * u + maxOf(digits.size.width.toFloat(), 26 * u) / 2, bottom - 23 * u)
                letter(digits, center.x, center.y + 12.5f * u, style.accent, Anchor.Center)
                penRing(center, 19 * u, style.todayFill, 2.2f * u)
                letter(type.fit(weekday, type.title, 17 * u, 40 * u), right - 9 * u, bottom - 21 * u, style.ink, Anchor.End)
                letter(type.fit(month, type.grid, 11 * u, 40 * u), right - 9 * u, bottom - 9 * u, style.ink, Anchor.End)
            }
            LayoutKind.Postcard -> {
                drawRect(style.paper, size = size)
                imageCrop(art, Rect(Offset.Zero, size))
                val digits = type.layout(number, type.title, 30 * u)
                val words = maxOf(type.layout(weekday, type.grid, 11 * u).size.width, type.layout(month, type.grid, 11 * u).size.width)
                val tag = Size(digits.size.width + words + 16 * u, 34 * u)
                val corner = Offset(6 * u, bottom - tag.height - 6 * u)
                drawRoundRect(style.paper, corner, tag, CornerRadius(8 * u))
                letter(digits, corner.x + 5 * u, corner.y + 27.5f * u, style.ink)
                val x = corner.x + digits.size.width + 9 * u
                letter(type.layout(weekday, type.grid, 11 * u), x, corner.y + 16 * u, style.accent)
                letter(type.layout(month, type.grid, 11 * u), x, corner.y + 27.5f * u, style.ink)
            }
            LayoutKind.Stand -> {
                drawRect(style.backdrop, size = size)
                val width = minOf(size.width * 0.9f, (bottom - 40 * u) * 16 / 9)
                val picture = Rect(Offset((right - width) / 2, 4 * u), Size(width, width * 9 / 16))
                val top = picture.top + picture.height * 0.85f
                drawRoundRect(style.paper, Offset(7 * u, top), Size(right - 14 * u, bottom - top + 8 * u), CornerRadius(4 * u))
                imageFit(art, picture)
                val middle = top + (bottom - top) * 0.56f
                val digits = type.layout(number, type.title, 31 * u)
                val day = type.fit(weekday, type.title, 13 * u, 36 * u)
                val total = digits.size.width + 5 * u + day.size.width
                letter(digits, (right - total) / 2, middle + 12 * u, style.accent)
                letter(day, (right + total) / 2, middle, style.ink, Anchor.End)
                letter(type.fit(month, type.grid, 11 * u, 36 * u), (right + total) / 2, middle + 12 * u, style.ink, Anchor.End)
            }
            LayoutKind.Split -> {
                val seam = bottom - 42 * u
                drawRect(style.paper, size = size)
                imageCrop(art, Rect(0f, 0f, right, seam))
                paintGrain(Size(right, seam))
                letter(type.layout(number, type.title, 42 * u), 6 * u, bottom - 7 * u, style.ink)
                letter(type.fit(weekday.uppercase(), type.title, 16 * u, 40 * u), right - 7 * u, bottom - 23 * u, style.accent, Anchor.End)
                letter(type.fit(month.uppercase(), type.grid, 13 * u, 40 * u), right - 7 * u, bottom - 8 * u, style.ink, Anchor.End)
            }
            LayoutKind.Strip -> {
                drawRect(style.paper, size = size)
                imageFit(art, Rect(right - 72 * u, bottom - 72 * u, right + 4 * u, bottom + 4 * u))
                letter(type.fit(scene.monthName, type.titleOf(scene), 20 * u, right - 14 * u), 7 * u, 23 * u, style.accent)
                letter(type.layout(number, type.grid, 36 * u), 7 * u, bottom - 22 * u, style.ink)
                letter(type.fit(weekday, type.grid, 11 * u, 34 * u), 7 * u, bottom - 8 * u, style.ink)
            }
        }
        scene.stickers[content.today]?.let { paintSticker(it, Offset(right - 15 * u, 15 * u), 25 * u) }
    }

    private fun stamp(size: Size) = Size(minOf(size.height, size.width * 0.46f), size.height)

    private fun listArea(size: Size): Rect {
        val stamp = stamp(size)
        val left = if (scene.rightToLeft) 14 * dp else stamp.width + 12 * dp
        return Rect(Offset(left, 34 * dp), Size(size.width - stamp.width - 26 * dp, size.height - 42 * dp))
    }

    private fun DrawScope.upcoming() {
        val stamp = stamp(size)
        val ground = if (scene.layout == LayoutKind.Stand) style.backdrop else style.paper
        drawRect(ground)
        clipRect(if (scene.rightToLeft) size.width - stamp.width else 0f, 0f, if (scene.rightToLeft) size.width else stamp.width, size.height) {
            translate(left = if (scene.rightToLeft) size.width - stamp.width else 0f) { today(stamp) }
        }
        val list = listArea(size)
        val ink = readable(ground, listOf(style.ink, style.accent))
        val accent = readable(ground, listOf(style.accent, style.weekend, style.ink))
        val anchor = if (scene.rightToLeft) Anchor.End else Anchor.Start
        val x = if (scene.rightToLeft) list.right else list.left
        letter(type.fit(scene.locale.longDate(content.today), type.grid, 13 * dp, list.width), x, 24 * dp, accent, anchor)
        if (content.upcoming.isEmpty()) {
            letter(type.fit(content.nothing, type.grid, 14 * dp, list.width), x, list.top + 24 * dp, ink, anchor)
        }
        rows(size).forEachIndexed { index, row ->
            val event = content.upcoming[index]
            letter(type.layout(event.title, type.grid, 15 * dp, list.width), x, row.top + 17 * dp, ink, anchor)
            letter(type.layout(whenText(event), type.grid, 11.5f * dp, list.width), x, row.top + 31 * dp, ink.copy(alpha = 0.78f), anchor)
        }
    }

    private fun whenText(event: Occurrence): String {
        val time = event.startMinute?.let(scene.locale::time) ?: content.allDay
        return when {
            event.startDate <= content.today -> time
            event.startDate == content.today.plus(1, DateTimeUnit.DAY) -> content.tomorrow + ", " + time
            else -> scene.locale.mediumDate(event.startDate) + ", " + time
        }
    }

    private fun artArea(size: Size): Rect =
        if (isWide(size)) Rect(0f, 0f, size.width * 0.42f, size.height) else Rect(0f, 0f, size.width, size.height * 0.34f)

    private fun titleBaseline(size: Size): Float = if (isWide(size)) size.height * 0.13f else size.height * 0.425f

    private fun datesArea(size: Size): Rect {
        val side = size.width * 0.04f
        val left = if (isWide(size)) artArea(size).right + side else side
        return Rect(left, titleBaseline(size) + size.height * 0.02f, size.width - side, size.height * 0.975f)
    }

    private fun DrawScope.month() {
        val picture = artArea(size)
        val dates = datesArea(size)
        val titleSize = size.height * 0.075f
        val baseline = titleBaseline(size)
        when (scene.layout) {
            LayoutKind.Stand -> {
                drawRect(style.backdrop)
                if (isWide(size)) {
                    drawRoundRect(style.paper, Offset(picture.right, 8 * dp), Size(size.width, size.height), CornerRadius(8 * dp))
                    imageFit(art, picture)
                } else {
                    val width = minOf(size.width * 0.94f, picture.height * 16 / 9)
                    val cats = Rect(Offset((size.width - width) / 2, picture.bottom - width * 9 / 16 + 6 * dp), Size(width, width * 9 / 16))
                    val top = cats.top + cats.height * 0.85f
                    drawRoundRect(style.paper, Offset(8 * dp, top), Size(size.width - 16 * dp, size.height), CornerRadius(8 * dp))
                    imageFit(art, cats)
                }
            }
            LayoutKind.Card, LayoutKind.Strip -> {
                drawRect(style.paper)
                imageFit(art, if (scene.layout == LayoutKind.Strip) picture.inflate(picture.height * 0.08f) else picture.deflate(4 * dp))
            }
            LayoutKind.Postcard -> {
                drawRect(style.paper)
                val window = Path().apply { addRoundRect(RoundRect(picture.deflate(7 * dp), CornerRadius(14 * dp))) }
                drawContext.canvas.save()
                drawContext.canvas.clipPath(window)
                imageCrop(art, picture.deflate(7 * dp), HighBias)
                drawContext.canvas.restore()
            }
            LayoutKind.Split -> {
                drawRect(style.paper)
                imageCrop(art, picture, HighBias)
                translate(picture.left, picture.top) { paintGrain(picture.size) }
            }
        }
        val year = type.layout(scene.year, type.grid, titleSize * 0.62f)
        val name = if (scene.layout == LayoutKind.Split) scene.monthName.uppercase() else scene.monthName
        val inset = dates.width * 0.025f
        val title = type.fit(name, type.titleOf(scene), titleSize, dates.width - year.size.width - inset * 4)
        val start = if (scene.rightToLeft) dates.right - inset else dates.left + inset
        val end = if (scene.rightToLeft) dates.left + inset else dates.right - inset
        val titleInk = if (scene.layout == LayoutKind.Split) style.ink else style.accent
        letter(title, start, baseline, titleInk, if (scene.rightToLeft) Anchor.End else Anchor.Start)
        letter(year, end, baseline, style.ink, if (scene.rightToLeft) Anchor.Start else Anchor.End)
        paintGrid(scene, monthGrid(size), type)
    }

    private companion object {
        /** Faces are in the upper half of the paintings, so a shallow crop keeps more of the top. */
        const val HighBias = 0.3f
    }

    private fun readable(ground: Color, inks: List<Color>): Color =
        inks.firstOrNull { contrast(it, ground) >= 4.5f } ?: lerp(ground, Color.Black, 0.8f)
}
