package app.mewnth

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.render.PageRoom
import app.mewnth.render.layoutFor
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/** Split screens, short windows, and large text. */
@OptIn(ExperimentalTestApi::class)
class SmallWindowTest {
    private val actions = listOf("Go to today", "Stickers", "New event", "Themes", "Settings")

    @Test
    fun everyDateHasRoomInWindowsOfAnyShape() {
        val themes = Mewnth(TestPlatform()).themes
        for (id in themes.ids) for (width in 200..1400 step 60) for (height in 200..1400 step 60) for (rows in 4..6) for (tray in listOf(60, 190)) {
            val page = Size(width.toFloat(), height.toFloat())
            val clear = Rect(0f, 24f, page.width, page.height - 48f - tray)
            if (clear.height < 40f) continue
            for (split in listOf(true, false)) {
                val pack = themes.pack(id)
                val room = PageRoom(page, clear, split && PageRoom.splits(page))
                val geometry = layoutFor(pack.layout).geometry(room, rows, 5, false, themes.artFacts(pack, YearMonth(2027, 5)))
                val where = "$id ${width}x$height rows=$rows tray=$tray split=${room.sideBySide}"
                val first = geometry.grid.cellRect(0, 0)
                val last = geometry.grid.cellRect(6, rows - 1)
                assertTrue(first.width > 0 && first.height > 0, where)
                assertTrue(first.top >= clear.top && last.bottom <= clear.bottom + 1 && first.left >= 0 && last.right <= page.width + 1, where)
                assertTrue(geometry.title.height > 0 && geometry.title.top >= clear.top - 1 && geometry.title.bottom <= first.top + 1, where)
                assertTrue(geometry.art.width >= 0 && geometry.art.height >= 0, where)
            }
        }
    }

    @Test
    fun theReportedSplitScreenKeepsItsDatesWithTheTrayOpen() {
        val screen = Screen("split", 640, 720, 2f, statusBar = 24, navigationBar = 48, fontScale = 1.6f)
        for (theme in listOf("doodle", "meadow", "peekaboo", "riso", "pantry")) screen.show(theme, trayOpen = true) {
            for (day in listOf(1, 15, 31)) {
                val date = bounds(" $day May")
                assertTrue(date.width >= 60 && date.height >= 24, "$theme $day $date")
            }
        }
    }

    @Test
    fun allFiveActionsStayOnScreen() {
        val windows = listOf(430 to 400, 320 to 300, 320 to 360, 260 to 500, 600 to 360, 800 to 360, 411 to 891)
        for ((width, height) in windows) for (direction in LayoutDirection.entries) {
            val screen = Screen("window", width * 2, height * 2, 2f, statusBar = 24, navigationBar = 24, fontScale = 1.3f)
            screen.show("riso", direction = direction) {
                val boxes = actions.map { bounds(it) }
                for ((action, box) in actions.zip(boxes)) {
                    val where = "$action in ${width}x$height $direction: $box"
                    assertTrue(box.width >= minOf(100f, (width - 28) * 2 / 5f - 1) && box.height >= 100 - 1, where)
                    assertTrue(box.left >= 0 && box.right <= width * 2 && box.bottom <= height * 2, where)
                }
                assertTrue(boxes.indices.all { a -> boxes.indices.all { b -> a == b || !boxes[a].overlaps(boxes[b]) } }, "$boxes")
                if (width == 800) assertTrue(boxes.all { it.left >= width }, "over the art, $direction: $boxes")
                assertTrue(boxes.all { it.top >= bounds(" 31 May").bottom - 1 }, "$width $height over the dates")
            }
        }
    }

    private fun Screen.show(
        theme: String,
        trayOpen: Boolean = false,
        direction: LayoutDirection = LayoutDirection.Ltr,
        check: ComposeUiTest.() -> Unit,
    ) {
        Locale.setDefault(Locale.UK)
        val app = Mewnth(TestPlatform())
        app.settings.setTheme(theme)
        val state = CalendarState(app, fixedClock(LocalDate(2027, 5, 15)))
        if (trayOpen) state.openStickerTray()
        runDesktopComposeUiTest(width = width, height = height) {
            setContent { Frame(direction) { App(state) } }
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription(" 31 May", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            check()
        }
    }

    private fun ComposeUiTest.bounds(label: String): Rect =
        onNode(hasContentDescription(label, substring = label.startsWith(" "))).fetchSemanticsNode().boundsInRoot
}
