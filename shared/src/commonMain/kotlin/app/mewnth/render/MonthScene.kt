package app.mewnth.render

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import app.mewnth.model.MonthGrid
import app.mewnth.platform.LocaleInfo
import app.mewnth.theme.ArtFacts
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.MonthStyle
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

@Immutable
data class StickerOnDate(val image: ImageBitmap, val tilt: Float)

/** Everything drawn on one month's page, apart from its art. */
@Immutable
data class MonthScene(
    val grid: MonthGrid,
    val layout: LayoutKind,
    val style: MonthStyle,
    val locale: LocaleInfo,
    val today: LocalDate?,
    val rightToLeft: Boolean = false,
    val marks: Map<LocalDate, Int> = emptyMap(),
    val art: ArtFacts = ArtFacts(),
    val stickers: Map<LocalDate, StickerOnDate> = emptyMap(),
    val focus: LocalDate? = null,
) {
    val monthNumber: Int get() = grid.month.month.number
    val monthName: String get() = locale.monthName(monthNumber)
    val year: String get() = locale.number(grid.month.year)
}

/** Placement of the seven columns and the weeks below them. */
@Immutable
data class GridMetrics(
    val left: Float,
    val top: Float,
    val cell: Size,
    val weekdayCenter: Float,
    val digitSize: Float,
    val weekdaySize: Float,
    val rightToLeft: Boolean,
) {
    fun cellRect(column: Int, row: Int): Rect {
        val slot = if (rightToLeft) 6 - column else column
        return Rect(Offset(left + slot * cell.width, top + row * cell.height), cell)
    }

    fun dayRect(grid: MonthGrid, date: LocalDate): Rect = cellRect(grid.column(date.day), grid.row(date.day))

    fun dateAt(grid: MonthGrid, point: Offset): LocalDate? {
        if (point.x < left || point.y < top) return null
        val slot = ((point.x - left) / cell.width).toInt()
        val row = ((point.y - top) / cell.height).toInt()
        return grid.dateAt(if (rightToLeft) 6 - slot else slot, row)
    }
}
