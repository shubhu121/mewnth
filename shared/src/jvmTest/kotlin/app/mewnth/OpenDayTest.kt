package app.mewnth

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.mewnth.render.layoutFor
import app.mewnth.theme.LayoutKind
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.Sheet
import kotlinx.coroutines.runBlocking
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
    fun askingForTheSameMonthAgainWorksAfterATurnWasInterrupted() {
        Locale.setDefault(Locale.UK)
        ImageComposeScene(540, 1200, Density(1.3f)) { App(state) }.use { scene ->
            scene.run(0, 200)
            state.deck.request(YearMonth(2027, 3))
            scene.run(216, 280)
            runBlocking { state.deck.drag(0.4f) }
            scene.run(296, 600)
            state.deck.request(YearMonth(2027, 3))
            scene.run(616, 3000)
            assertEquals(YearMonth(2027, 3), state.deck.month)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun aStickerInHandIsPutBackWhenALinkOpensADay() {
        Locale.setDefault(Locale.UK)
        ImageComposeScene(540, 1200, Density(1.3f)) { App(state) }.use { scene ->
            state.openStickerTray()
            state.hand.picked = "doodle/stickers/bloom.webp"
            scene.run(0, 400)
            state.openDay(LocalDate(2027, 1, 14))
            scene.run(416, 1200)
            assertEquals(null, state.hand.picked)
            state.sheet = null
            scene.run(1216, 2000)
            val card = layoutFor(LayoutKind.Card).geometry(Size(540f, 1200f - 76 * 1.3f), rows = 5, monthNumber = 1, rightToLeft = false)
            val tap = card.grid.cellRect(column = 3, row = 2).center + card.page.topLeft
            scene.sendPointerEvent(PointerEventType.Press, tap, timeMillis = 2000, type = PointerType.Touch)
            scene.run(2016, 2064)
            scene.sendPointerEvent(PointerEventType.Release, tap, timeMillis = 2064, type = PointerType.Touch)
            scene.run(2080, 2600)
            assertEquals(Sheet.Day(LocalDate(2027, 1, 14)), state.sheet)
            assertEquals(emptyMap(), state.app.events.contents.value.stickers)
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
