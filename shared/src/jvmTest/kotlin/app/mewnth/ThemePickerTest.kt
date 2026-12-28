package app.mewnth

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.Sheet
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ThemePickerTest {
    @Test
    fun aThemeCanBeSeenAndChosenOnShortScreens() {
        Locale.setDefault(Locale.UK)
        for ((width, height) in listOf(800 to 360, 580 to 300, 320 to 360, 411 to 891)) for (text in listOf(1f, 1.6f)) {
            val screen = Screen("short", width * 2, height * 2, 2f, statusBar = 24, navigationBar = 48, fontScale = text)
            val app = Mewnth(TestPlatform())
            val state = CalendarState(app, fixedClock(LocalDate(2027, 1, 15)))
            state.sheet = Sheet.Themes
            runDesktopComposeUiTest(width = screen.width, height = screen.height) {
                setContent { screen.Frame { App(state) } }
                waitForIdle()
                val preview = onNode(hasContentDescription("Meadow"))
                val size = onNode(hasContentDescription("Doodle")).fetchSemanticsNode().boundsInRoot
                assertTrue(size.height >= 160 && size.width >= 200, "$width by $height at $text: $size")
                preview.assertIsDisplayed()
                onNode(hasContentDescription("Doodle")).performTouchInput { swipeLeft(startX = right * 0.9f, endX = right * 0.1f) }
                waitForIdle()
                assertEquals("doodle", app.settings.state.value.themeId, "only looking")
                onNode(hasText("Use Meadow")).assertIsDisplayed().performClick()
                waitForIdle()
            }
            assertEquals("meadow", app.settings.state.value.themeId, "$width by $height at $text")
        }
    }

    @Test
    fun aTapAnywhereOnACardAppliesThatTheme() {
        // The picture, the heading, the dates, and the padding at two edges.
        val spots = listOf(Offset(0.5f, 0.2f), Offset(0.5f, 0.55f), Offset(0.6f, 0.8f), Offset(0.03f, 0.5f), Offset(0.5f, 0.99f))
        for ((from, to) in listOf("doodle" to "Meadow", "meadow" to "Peekaboo", "peekaboo" to "Riso", "riso" to "Pantry", "pantry" to "Riso")) {
            for (spot in spots) picker(from) { state ->
                val forward = to != "Riso" || from == "peekaboo"
                card(name(from)).performTouchInput { if (forward) swipeLeft() else swipeRight() }
                waitForIdle()
                assertEquals(from, theme(state), "browsing to $to")
                card(to).performTouchInput { click(Offset(width * spot.x, height * spot.y)) }
                waitForIdle()
                assertEquals(to.lowercase(), theme(state), "$from to $to at $spot")
                assertNull(state.sheet, "closes after $to")
            }
        }
    }

    @Test
    fun theCardPeekingInFromTheSideIsTheOneApplied() = picker("doodle") { state ->
        card("Meadow").performTouchInput { click(Offset(20f, height / 2f)) }
        waitForIdle()
        assertEquals("meadow", theme(state))
        assertNull(state.sheet)
    }

    @Test
    fun theThemeInUseStaysWhenItsCardIsTapped() = picker("riso") { state ->
        card("Riso").performClick()
        waitForIdle()
        assertEquals("riso", theme(state))
        assertNull(state.sheet)
    }

    @Test
    fun draggingACardOrTappingBesideItAppliesNothing() = picker("meadow") { state ->
        fun still(what: String) {
            waitForIdle()
            assertEquals("meadow", theme(state), what)
            assertNotNull(state.sheet, what)
        }
        card("Meadow").performTouchInput { swipeLeft() }
        still("to the next")
        card("Peekaboo").performTouchInput { swipeRight() }
        still("and back")
        card("Doodle").performTouchInput { swipe(centerRight - Offset(20f, 0f), centerRight + Offset(60f, 0f), 400) }
        still("a short drag on the card beside it")
        card("Peekaboo").performTouchInput {
            down(centerLeft + Offset(20f, 0f))
            repeat(8) { moveBy(Offset(-12f, 0f)) }
            repeat(8) { moveBy(Offset(12f, 0f)) }
            up()
        }
        still("a drag that comes back to where it began")
        card("Peekaboo").performTouchInput { swipe(centerLeft + Offset(20f, 0f), centerLeft + Offset(20f, 60f), 400) }
        still("a drag down the card beside it")
        onNode(hasText("Themes")).performTouchInput { click() }
        still("the heading of the sheet")
    }

    @Test
    fun tappingOutsideThePickerKeepsTheTheme() = picker("doodle") { state ->
        card("Doodle").performTouchInput { swipeLeft() }
        waitForIdle()
        onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(width / 2f, 40f)) }
        waitForIdle()
        assertNull(state.sheet)
        assertEquals("doodle", theme(state))
    }

    private fun name(id: String) = id.replaceFirstChar { it.uppercase() }

    private fun theme(state: CalendarState) = state.app.settings.state.value.themeId

    private fun ComposeUiTest.card(name: String) = onNode(hasContentDescription(name))

    private fun picker(theme: String, check: ComposeUiTest.(CalendarState) -> Unit) {
        Locale.setDefault(Locale.UK)
        val app = Mewnth(TestPlatform())
        app.settings.setTheme(theme)
        val state = CalendarState(app, fixedClock(LocalDate(2027, 1, 15)))
        state.sheet = Sheet.Themes
        val screen = Screen.Phone
        runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            setContent { screen.Frame { App(state) } }
            waitForIdle()
            check(state)
        }
    }
}
