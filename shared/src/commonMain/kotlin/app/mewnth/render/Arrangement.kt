package app.mewnth.render

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.mewnth.theme.ArtFacts

/** How tall the art would like to be, in hundredths of the page width. */
internal class ArtRoom(val least: Float, val ideal: Float, val most: Float, val bleeds: Boolean = false)

/** The three bands of a page. [unit] is a hundredth of the width the lettering is scaled to. */
internal class Bands(val art: Rect, val title: Rect, val dates: Rect, val unit: Float) {
    /** Leaves room for five weeks even in February, so the page looks alike from month to month. */
    fun grid(rows: Int, digit: Float, weekday: Float, rightToLeft: Boolean): GridMetrics {
        val header = HeaderHeight * unit
        val cell = Size(dates.width / 7, (dates.height - header) / maxOf(5, rows))
        return GridMetrics(
            left = dates.left,
            top = dates.top + header,
            cell = cell,
            weekdayCenter = dates.top + header * 0.5f,
            digitSize = minOf(digit * unit, cell.height * 0.62f),
            weekdaySize = weekday * unit,
            rightToLeft = rightToLeft,
        )
    }
}

private const val HeaderHeight = 8f
private const val SideInset = 4.6f
private const val LeastRow = 9.6f
private const val MostRow = 16f
private const val LeastTitle = 0.6f

/**
 * Divides a page between art, title, and dates. The dates get the full width. Short pages take height from the weeks
 * first, then from the art, and tall pages give it back in the same order, so nothing is stretched or left over.
 */
internal fun arrange(room: PageRoom, art: ArtRoom, titleHeight: Float, rows: Int, artFirst: Boolean = true): Bands {
    val clear = room.clear
    if (room.sideBySide) return arrangeSideBySide(room, art, titleHeight)

    // When a window is too short for the smallest heading and all the weeks, everything is set smaller together.
    val essential = titleHeight * LeastTitle + HeaderHeight + rows * LeastRow + 1f
    val u = minOf(room.page.width / 100, clear.height / essential)
    val left = clear.left + SideInset * room.page.width / 100
    val right = clear.right - SideInset * room.page.width / 100
    val top = if (art.bleeds) 0f else clear.top
    val bottom = clear.bottom - u
    val bar = if (art.bleeds) clear.top * 0.5f else 0f

    var title = titleHeight * u
    val header = HeaderHeight * u
    fun free() = bottom - top - title - header
    var row = ((free() - art.ideal * u - bar) / 5).coerceIn(LeastRow * u, MostRow * u)
    // On a short screen six weeks would be too tight to tap in the room of five.
    row = maxOf(row, LeastRow * u * rows / 5)
    var picture = free() - row * 5
    val spill = picture - art.most * u - bar
    if (spill > 0) {
        row += spill * 0.5f / 5
        title += spill * 0.5f
        picture -= spill
    }
    if (picture < art.least * u) {
        title -= (art.least * u - picture).coerceAtMost(title * (1 - LeastTitle))
        picture = free() - row * 5
    }
    // A sliver of art is worse than none, but the page still has to start below the status bar.
    val underBar = clear.top - top
    if (picture < 14 * u + underBar) {
        picture = underBar
        row = free() / 5 - underBar / 5
    }
    val dates = header + row * 5
    return if (artFirst) {
        Bands(
            art = Rect(if (art.bleeds) 0f else left, top, if (art.bleeds) room.page.width else right, top + picture),
            title = Rect(left, top + picture, right, top + picture + title),
            dates = Rect(left, bottom - dates, right, bottom),
            unit = u,
        )
    } else {
        Bands(
            art = Rect(left, bottom - picture, right, bottom),
            title = Rect(left, top, right, top + title),
            dates = Rect(left, top + title, right, top + title + dates),
            unit = u,
        )
    }
}

/**
 * A window wider than it is tall: art on one side, dates on the other. The system draws all the icons of a bar in one
 * color, so art stops short of a bar that would lie half on it and half on the paper.
 */
private fun arrangeSideBySide(room: PageRoom, art: ArtRoom, titleHeight: Float): Bands {
    val clear = room.clear
    val middle = clear.center.x
    val inset = clear.width * 0.025f
    val dates = Rect(middle + inset, clear.top, clear.right - inset, clear.bottom)
    val u = minOf(dates.width / 100, dates.height / (titleHeight + HeaderHeight + 5 * 11f))
    val title = titleHeight * u
    return Bands(
        art = if (art.bleeds) Rect(room.buttonsLeft, clear.top, middle, room.page.height - room.buttonsBottom) else Rect(clear.left + inset, clear.top, middle - inset, clear.bottom),
        title = Rect(dates.left, dates.top, dates.right, dates.top + title),
        dates = Rect(dates.left, dates.top + title, dates.right, dates.bottom),
        unit = u,
    )
}

/** Places a cut-out so that its drawing, not its empty margin, fills [band] and sits in its middle. */
internal fun placeDrawing(facts: ArtFacts, band: Rect, aspect: Float): Rect {
    if (band.height <= 0f) return Rect(band.center, 0f)
    val drawn = facts.bounds
    val width = minOf(band.width / drawn.width, band.height * 0.94f / drawn.height * aspect)
    val size = Size(width, width / aspect)
    val left = band.center.x - drawn.center.x * size.width
    val top = band.center.y - drawn.center.y * size.height
    return Rect(left, top, left + size.width, top + size.height)
}
