package app.mewnth.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize
import app.mewnth.render.MonthScene
import app.mewnth.render.TypeCase
import app.mewnth.theme.LayoutKind

internal data class MonthHeadingBounds(val month: Rect, val year: Rect, val number: Rect? = null)

internal fun measureMonthHeading(scene: MonthScene, title: Rect, type: TypeCase, minimum: Size): MonthHeadingBounds {
    if (title.isEmpty) return MonthHeadingBounds(Rect.Zero, Rect.Zero)
    val printed = scene.printedHeading(title, type)
    if (scene.layout == LayoutKind.Strip) {
        val divide = printed.month.bottom
        return MonthHeadingBounds(
            printed.month.expandWithin(title.copy(bottom = divide), minimum),
            printed.year.expandWithin(title.copy(top = divide), minimum),
        )
    }
    val labels = listOfNotNull(printed.month, printed.year, printed.number)
    fun target(label: Rect): Rect {
        var room = title
        for (other in labels) {
            if (other === label) continue
            room = if (other.center.x < label.center.x) {
                room.copy(left = maxOf(room.left, (other.right + label.left) / 2))
            } else {
                room.copy(right = minOf(room.right, (other.left + label.right) / 2))
            }
        }
        return label.expandWithin(room, minimum)
    }
    return MonthHeadingBounds(target(printed.month), target(printed.year), printed.number?.let(::target))
}

private fun Rect.expandWithin(room: Rect, minimum: Size): Rect {
    if (room.isEmpty) return Rect.Zero
    val w = maxOf(width + minimum.width / 4, minimum.width).coerceAtMost(room.width)
    val h = maxOf(height + minimum.height / 4, minimum.height).coerceAtMost(room.height)
    val x = (center.x - w / 2).coerceAtMost(room.right - w).coerceAtLeast(room.left)
    val y = (center.y - h / 2).coerceAtMost(room.bottom - h).coerceAtLeast(room.top)
    return Rect(Offset(x, y), Size(w, h)).intersect(room)
}

private fun MonthScene.printedHeading(box: Rect, type: TypeCase): MonthHeadingBounds {
    val inset = box.width * 0.025f
    fun TextLayoutResult.atEdge(right: Boolean, baseline: Float): Rect {
        val left = if (right) box.right - inset - size.width else box.left + inset
        return Rect(Offset(left, baseline - firstBaseline), size.toSize())
    }
    fun TextLayoutResult.parts(origin: Offset, number: Rect? = null): MonthHeadingBounds {
        val end = layoutInput.text.length
        fun range(start: Int, end: Int) = getPathForRange(start, end).getBounds().translate(origin)
        return MonthHeadingBounds(range(0, monthName.length), range(end - year.length, end), number)
    }
    return when (layout) {
        LayoutKind.Card -> {
            val size = minOf(box.height * 0.74f, box.width * 0.17f)
            val baseline = box.center.y + size * 0.36f
            val date = type.layout(year, type.grid, size / 2)
            val name = type.fit(monthName, type.titleOf(this), size, box.width - date.size.width - inset * 4)
            MonthHeadingBounds(name.atEdge(rightToLeft, baseline), date.atEdge(!rightToLeft, baseline))
        }
        LayoutKind.Postcard -> {
            val size = minOf(box.height * 0.86f, box.width * 0.21f)
            val baseline = box.center.y + size * 0.36f
            val number = type.layout(locale.number(monthNumber, 2), type.titleOf(this), size)
            val label = type.fit("$monthName  $year", type.grid, size * 0.37f, box.width - number.size.width - inset * 4)
            label.parts(label.atEdge(!rightToLeft, baseline).topLeft, number.atEdge(rightToLeft, baseline))
        }
        LayoutKind.Stand -> {
            val size = minOf(box.height * 0.44f, box.width * 0.115f)
            val label = type.fit("$monthName  $year", type.titleOf(this), size, box.width * 0.94f)
            val origin = Offset(box.center.x - label.size.width / 2f, box.top + box.height * 0.72f - label.firstBaseline)
            label.parts(origin)
        }
        LayoutKind.Split -> posterHeading(box, type)
        LayoutKind.Strip -> stripHeading(box, type)
    }
}

private fun MonthScene.posterHeading(box: Rect, type: TypeCase): MonthHeadingBounds {
    val size = minOf(box.height * 0.84f, box.width * 0.20f)
    val inset = box.width * 0.015f
    val room = box.width - inset * 2 - size * 0.62f
    val width = minOf(room, type.layout(monthName.uppercase(), type.titleOf(this), size).size.width * 1.75f)
    val left = if (rightToLeft) box.right - inset - width else box.left + inset
    val baseline = box.center.y + size * 0.40f
    val pivot = if (rightToLeft) box.left + inset + size * 0.36f else box.right - inset
    val date = type.fit(year, type.grid, size * 0.46f, size * 0.8f)
    return MonthHeadingBounds(
        Rect(left, box.top, left + width, box.bottom),
        Rect(Offset(pivot - date.firstBaseline, baseline - date.size.width), Size(date.size.height.toFloat(), date.size.width.toFloat())),
    )
}

private fun MonthScene.stripHeading(title: Rect, type: TypeCase): MonthHeadingBounds {
    val unit = minOf(title.width / 88, title.height / 38)
    val left = title.center.x - 44 * unit
    val top = title.center.y - 18.5f * unit
    val date = type.layout(year, type.grid, 6.8f * unit)
    val yearLeft = when (monthNumber) {
        1, 2, 8, 10 -> left + unit
        else -> left + 87 * unit - date.size.width
    }
    val line = Offset(yearLeft, top + 36.6f * unit - date.firstBaseline)
    return MonthHeadingBounds(
        Rect(left, title.top, left + 88 * unit, top + 28.5f * unit),
        Rect(line, date.size.toSize()),
    )
}
