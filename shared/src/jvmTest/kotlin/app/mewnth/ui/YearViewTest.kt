package app.mewnth.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.Screen
import app.mewnth.TestPlatform
import app.mewnth.data.ThemeLibrary
import app.mewnth.model.MonthGrid
import app.mewnth.platform.Platform
import app.mewnth.render.contrast
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class YearViewTest {
    private val platform = TestPlatform(Locale.UK)
    private val themes = ThemeLibrary(platform)
    private val locale = platform.locale()
    private val leapDay = LocalDate(2028, 2, 29)

    @Test
    fun twelveWholeMonthButtonsAndTwoYearArrowsStayClearOfTheToolbar() {
        val screen = Screen.Phone
        val opened = mutableListOf<YearMonth>()
        val steps = mutableListOf<Int>()
        runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            setContent {
                screen.Frame {
                    YearView(
                        leapDay, LocalDate(2028, 12, 24), themes.pack("meadow"), themes, locale, DayOfWeek.MONDAY,
                        opened::add, steps::add, margins = PaddingValues(top = 32.dp, bottom = 84.dp),
                    )
                }
            }
            val buttons = onAllNodes(hasClickAction()).assertCountEquals(14).fetchSemanticsNodes()
            for (button in buttons) {
                val box = button.boundsInRoot
                assertTrue(box.width >= 48 * screen.density && box.height >= 48 * screen.density, "$box")
                assertTrue(box.top >= 32 * screen.density && box.bottom <= screen.height - 84 * screen.density, "$box")
                assertTrue(buttons.none { it != button && it.boundsInRoot.overlaps(box) })
            }
            val selected = onNode(hasContentDescription("February 2028")).assertIsSelected().fetchSemanticsNode()
            assertEquals("Tuesday 29 February", selected.config[SemanticsProperties.StateDescription])
            val current = onNode(hasContentDescription("December 2028")).fetchSemanticsNode()
            assertEquals("Today, Sunday 24 December", current.config[SemanticsProperties.StateDescription])
            for (index in 1..12) {
                onNode(hasContentDescription("${locale.monthName(index)} 2028")).performTouchInput {
                    click(percentOffset(0.5f, if (index % 2 == 0) 0.1f else 0.93f))
                }
            }
            onNode(hasContentDescription("2027")).performClick()
            onNode(hasContentDescription("2029")).performClick()
        }
        assertEquals((1..12).map { YearMonth(2028, it) }, opened)
        assertEquals(listOf(-1, 1), steps)
    }

    @Test
    fun realPixelsFollowTheWeekStartIncludingLeapDayAndTheSixthRow() {
        val screen = Screen.Phone
        for (direction in LayoutDirection.entries) runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            var start by mutableStateOf(DayOfWeek.SUNDAY)
            setContent {
                screen.Frame(direction) {
                    YearView(leapDay, leapDay, themes.pack("doodle"), themes, locale, start, {}, {})
                }
            }
            for (first in listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY)) {
                start = first
                waitForIdle()
                for (number in 1..12) {
                    val image = onNode(hasContentDescription("${locale.monthName(number)} 2028")).captureToImage()
                    val pixels = image.toPixelMap()
                    val metrics = miniMonthGrid(Size(image.width.toFloat(), image.height.toFloat()), direction == LayoutDirection.Rtl)
                    val grid = MonthGrid(YearMonth(2028, number), first)
                    for (row in 0..5) for (column in 0..6) {
                        val cell = metrics.cellRect(column, row)
                        val date = grid.dateAt(column, row)
                        var ink = 0
                        for (x in cell.left.toInt() until cell.right.toInt()) for (y in cell.top.toInt() until cell.bottom.toInt()) {
                            if (pixels[x, y].luminance() < 0.5f) ink++
                        }
                        val where = "$first $direction $number $column,$row $date"
                        assertEquals(date != null, ink > 0, where)
                        assertEquals(date == leapDay, ink > cell.width * cell.height * 0.4f, where)
                    }
                }
            }
        }
    }

    @Test
    fun scrollingLargeTypeDoesNotChangeYearsOrOpenMonths() {
        val screen = Screen("compact", 640, 1136, 2f, fontScale = 1.6f)
        for (direction in LayoutDirection.entries) {
            val opened = mutableListOf<YearMonth>()
            val steps = mutableListOf<Int>()
            runDesktopComposeUiTest(width = screen.width, height = screen.height) {
                setContent {
                    screen.Frame(direction) {
                        YearView(
                            leapDay, leapDay, themes.pack("pantry"), themes, locale, DayOfWeek.MONDAY,
                            opened::add, steps::add, margins = PaddingValues(top = 24.dp, bottom = 108.dp),
                        )
                    }
                }
                val february = onNode(hasContentDescription("February 2028"))
                february.assertIsDisplayed()
                onRoot().performTouchInput { swipe(percentOffset(0.4f, 0.76f), percentOffset(0.45f, 0.2f)) }
                waitForIdle()
                february.assertIsNotDisplayed()
                assertTrue(opened.isEmpty() && steps.isEmpty())
                onRoot().performTouchInput { swipeLeft() }
                onRoot().performTouchInput { swipeRight() }
                onNode(hasContentDescription("December 2028")).performScrollTo().assertIsDisplayed().performClick()
            }
            assertEquals(if (direction == LayoutDirection.Ltr) listOf(1, -1) else listOf(-1, 1), steps)
            assertEquals(listOf(YearMonth(2028, 12)), opened)
        }
    }

    @Test
    fun splitScreenRevealsTheFocusedMonthAndRefreshesTodayAfterAYearChange() {
        val screen = Screen("split", 640, 720, 2f, fontScale = 2f)
        val today = LocalDate(2028, 12, 31)
        var focus by mutableStateOf(today)
        runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            setContent {
                screen.Frame {
                    YearView(
                        focus, today, themes.pack("riso"), themes, locale, DayOfWeek.SUNDAY,
                        onMonthClick = {},
                        onYearStep = { focus = LocalDate(focus.year + it, focus.month, focus.day) },
                        margins = PaddingValues(top = 24.dp, bottom = 108.dp),
                    )
                }
            }
            val december = onNode(hasContentDescription("December 2028")).assertIsDisplayed().assertIsSelected()
            assertEquals("Today, Sunday 31 December", december.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
            assertTrue(december.fetchSemanticsNode().boundsInRoot.height >= 340f)
            onNode(hasContentDescription("2029")).performClick()
            val next = onNode(hasContentDescription("December 2029")).assertIsDisplayed().assertIsSelected()
            assertEquals("Monday 31 December", next.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
            focus = LocalDate(2029, 1, 1)
            onNode(hasContentDescription("January 2029")).assertIsDisplayed().assertIsSelected()
        }
    }

    @Test
    fun changingThemesReadsOnlyTwoSmallStickersPerYearPage() {
        val assets = ConcurrentLinkedQueue<String>()
        val sizes = ConcurrentLinkedQueue<Int>()
        val tracked = ThemeLibrary(object : Platform by platform {
            override fun readAsset(path: String): ByteArray = platform.readAsset(path).also {
                if (path.endsWith(".webp")) assets.add(path)
            }

            override fun decodeImage(bytes: ByteArray, maxWidth: Int, drawable: Boolean): ImageBitmap =
                platform.decodeImage(bytes, maxWidth, drawable).also { sizes.add(it.width) }
        })
        runDesktopComposeUiTest(width = 411, height = 891) {
            var theme by mutableStateOf(tracked.ids.first())
            setContent { YearView(leapDay, leapDay, tracked.pack(theme), tracked, locale, DayOfWeek.MONDAY, {}, {}) }
            for ((index, id) in tracked.ids.withIndex()) {
                theme = id
                waitUntil(timeoutMillis = 5_000) { sizes.size >= (index + 1) * 2 }
                assertEquals(2, assets.count { "/$id/stickers/" in it })
            }
        }
        assertEquals(10, assets.size)
        assertTrue(sizes.all { it <= 160 })
    }

    @Test
    fun everyInkAndMarkContrastsWithItsOwnPaper() {
        for (id in themes.ids) {
            val pack = themes.pack(id)
            for (page in pack.months) {
                val paper = YearPaper(pack, page)
                assertTrue(contrast(paper.titleInk, paper.cover) >= 4.5f, id)
                assertTrue(contrast(page.ink, paper.cover) >= 4.5f, id)
                assertTrue(contrast(paper.ink, paper.sheet) >= 4.5f, id)
                for (style in pack.months) {
                    assertTrue(contrast(style.accent, style.paper) >= 4.5f, id)
                    assertTrue(contrast(paper.onSheet(style.weekend, style), paper.sheet) >= 4.5f, id)
                    assertTrue(contrast(paper.onSheet(style.todayFill, style), paper.sheet) >= 4.5f, id)
                }
            }
        }
    }
}
