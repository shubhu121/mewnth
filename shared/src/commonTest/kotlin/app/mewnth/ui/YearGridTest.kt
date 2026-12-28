package app.mewnth.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import app.mewnth.model.MonthGrid
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YearGridTest {
    @Test
    fun allTwelveFitTallPhonesAndReflowBeforeShrinkingDates() {
        for ((width, height) in listOf(360 to 664, 411 to 775, 891 to 303, 800 to 956)) {
            val layout = YearLayout(width.dp, height.dp, 1f)
            assertTrue(layout.header + layout.rowHeight * (12 / layout.columns) <= height.dp)
        }
        assertEquals(3, YearLayout(411.dp, 775.dp, 1f).columns)
        assertEquals(6, YearLayout(891.dp, 303.dp, 1f).columns)
        assertEquals(2, YearLayout(411.dp, 775.dp, 1.6f).columns)
        assertEquals(2, YearLayout(320.dp, 436.dp, 1f).columns)
        assertEquals(1, YearLayout(260.dp, 400.dp, 2f).columns)
    }

    @Test
    fun sixWeeksAndWeekdayLabelsFitEveryMiniature() {
        for (width in 220..1040 step 20) for (height in 180..1000 step 80) for (scale in listOf(1f, 1.6f, 2f)) {
            val layout = YearLayout(width.dp, height.dp, scale)
            val tile = Size((width - 8f) / layout.columns - 4, layout.rowHeight.value - 4)
            val grid = miniMonthGrid(tile, rightToLeft = false)
            val first = grid.cellRect(0, 0)
            val last = grid.cellRect(6, 5)
            val where = "${width}x$height, $scale, $tile"
            assertEquals(0, 12 % layout.columns, where)
            assertTrue(grid.digitSize >= 9f, where)
            assertTrue(grid.weekdayCenter + grid.weekdaySize / 2 < first.top, where)
            assertTrue(first.left > 0 && last.right < tile.width && last.bottom < tile.height, where)
        }
    }

    @Test
    fun leapDayAndSixthWeekMirrorWithTheHeaders() {
        val size = Size(142f, 162f)
        for (start in DayOfWeek.entries) for (date in listOf(LocalDate(2028, 2, 29), LocalDate(2027, 5, 31))) {
            val month = MonthGrid(YearMonth(date.year, date.month), start)
            val left = miniMonthGrid(size, rightToLeft = false)
            val right = miniMonthGrid(size, rightToLeft = true)
            val at = left.dayRect(month, date).center
            val mirrored = right.dayRect(month, date).center
            assertEquals(size.width, at.x + mirrored.x, 0.001f)
            assertEquals(date, left.dateAt(month, at))
            assertEquals(date, right.dateAt(month, mirrored))
            assertEquals(date.dayOfWeek, month.weekday(month.column(date.day)))
        }
    }
}
