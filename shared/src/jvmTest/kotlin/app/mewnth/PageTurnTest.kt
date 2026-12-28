package app.mewnth

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.model.index
import app.mewnth.model.yearMonth
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.CalendarView
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PageTurnTest {
    private val themes = listOf("doodle", "meadow", "peekaboo", "riso", "pantry")

    @Test
    fun everyThemeTurnsItsPagesTheWayDoodleDoes() {
        val doodle = turns("doodle")
        assertEquals(listOf(1, 1, 0, 0, 0, 0), doodle.map { it.last().toInt() }, "months away from the first after each swipe")
        assertTrue(doodle[0].any { it > 0.3f && it < 0.7f }, "the page follows the finger")
        assertTrue(doodle[1].any { it > 1.1f } && doodle[3].any { it < -0.1f }, "and falls back when it is let go early")
        for (theme in themes - "doodle") assertEquals(doodle, turns(theme), theme)
    }

    @Test
    fun pagesTurnTheOtherWayInRightToLeftLanguages() {
        for (theme in themes) deck(theme, LayoutDirection.Rtl) { state ->
            swipe(state, Offset(0.75f, 0f))
            assertEquals(1, state.months(), theme)
            swipe(state, Offset(-0.75f, 0f))
            assertEquals(0, state.months(), theme)
        }
    }

    /** A busy phone reports a swipe in a few long moves, and the first one counts too. */
    @Test
    fun aSwipeOnABusyPhoneStillTurnsThePage() = deck("meadow") { state ->
        for ((direction, months) in listOf(-1 to 1, 1 to 0)) {
            onRoot().performTouchInput {
                down(Offset(width * (0.5f - direction * 0.35f), centerY))
                moveBy(Offset(direction * width * 0.45f, 0f), delayMillis = 150)
                moveBy(Offset(direction * width * 0.25f, 0f), delayMillis = 150)
                up()
            }
            mainClock.advanceTimeBy(1_500)
            assertEquals(months, state.months(), "swiping ${if (direction < 0) "forward" else "back"}")
        }
    }

    /** Pulling a page part of the way and flicking it back leaves it where it was. */
    @Test
    fun flickingAPageBackCancelsTheTurn() = deck("meadow") { state ->
        onRoot().performTouchInput {
            down(Offset(width * 0.85f, centerY))
            repeat(14) { moveBy(Offset(-width * 0.04f, 0f), delayMillis = 16) }
            repeat(5) { moveBy(Offset(width * 0.03f, 0f), delayMillis = 16) }
            up()
        }
        mainClock.advanceTimeBy(1_500)
        assertEquals(0, state.months())
    }

    /** Where the pages are in every frame of: forward, forward but let go early, back, back but let go early, up, and down. */
    private fun turns(theme: String): List<List<Float>> {
        val frames = mutableListOf<List<Float>>()
        deck(theme) { state ->
            for (by in listOf(Offset(-0.75f, 0f), Offset(-0.2f, 0f), Offset(0.75f, 0f), Offset(0.2f, 0f), Offset(0f, -0.5f), Offset(0f, 0.5f))) {
                frames += swipe(state, by)
            }
        }
        return frames
    }

    private fun ComposeUiTest.swipe(state: CalendarState, by: Offset): List<Float> {
        val frames = mutableListOf<Float>()
        fun next() {
            mainClock.advanceTimeByFrame()
            frames += state.deck.position.value
        }
        onRoot().performTouchInput { down(center - Offset(by.x * width / 2, by.y * height / 2)) }
        repeat(12) {
            onRoot().performTouchInput { moveBy(Offset(by.x * width / 12, by.y * height / 12), delayMillis = 16) }
            next()
        }
        // Held still for a moment, so that letting go is not a fling.
        repeat(12) {
            onRoot().performTouchInput { moveBy(Offset.Zero, delayMillis = 16) }
            next()
        }
        onRoot().performTouchInput { up() }
        repeat(90) { next() }
        assertTrue(!state.deck.isMoving, "still moving after $by")
        assertEquals(CalendarView.Month, state.nav.view, "opened another view after $by")
        assertEquals(state.deck.month, state.nav.focus.yearMonth)
        assertNull(state.sheet, "opened a day after $by")
        return frames
    }

    private fun CalendarState.months(): Int = deck.month.index - today.let { it.year * 12 + it.month.ordinal }

    private fun deck(theme: String, direction: LayoutDirection = LayoutDirection.Ltr, check: ComposeUiTest.(CalendarState) -> Unit) {
        val app = Mewnth(TestPlatform())
        app.settings.setTheme(theme)
        val state = CalendarState(app, fixedClock(LocalDate(2027, 5, 15)))
        val screen = Screen.Phone
        runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            setContent { screen.Frame(direction) { App(state) } }
            waitForIdle()
            mainClock.autoAdvance = false
            check(state)
        }
    }
}
