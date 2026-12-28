package app.mewnth

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.Sheet
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** Widgets and notifications open a day from outside the screen, sometimes before it is drawn. */
class OpenDayTest {
    private val state = CalendarState(Mewnth(TestPlatform()), fixedClock(LocalDate(2027, 1, 15)))

    private fun ImageComposeScene.run(fromMs: Long, toMs: Long) {
        for (time in fromMs..toMs step 16) {
            render(time * 1_000_000)
            Thread.sleep(1)
        }
    }

    @Test
    fun aDayInAnotherMonthTurnsTheDeckToIt() {
        Locale.setDefault(Locale.UK)
        ImageComposeScene(540, 1200, Density(1.3f)) { App(state) }.use { scene ->
            scene.run(0, 200)
            state.openDay(LocalDate(2027, 2, 3))
            scene.run(216, 2500)
            assertEquals(YearMonth(2027, 2), state.deck.month)
            state.openDay(LocalDate(2028, 6, 9))
            scene.run(2516, 5000)
            assertEquals(YearMonth(2028, 6), state.deck.month)
            assertEquals(Sheet.Day(LocalDate(2028, 6, 9)), state.sheet)
        }
    }

    @Test
    fun aDayAskedForBeforeTheFirstFrameIsShown() {
        Locale.setDefault(Locale.UK)
        state.openDay(LocalDate(2026, 11, 30))
        ImageComposeScene(540, 1200, Density(1.3f)) { App(state) }.use { scene ->
            scene.run(0, 2500)
            assertEquals(YearMonth(2026, 11), state.deck.month)
            assertEquals(Sheet.Day(LocalDate(2026, 11, 30)), state.sheet)
        }
    }
}
