package app.mewnth

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.mewnth.render.CardLayout
import app.mewnth.render.PageRoom
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.CalendarView
import app.mewnth.ui.Sheet
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Widgets and notifications open a day from outside the screen, sometimes before it is drawn. */
class OpenDayTest {
    private val state = CalendarState(Mewnth(TestPlatform()), fixedClock(LocalDate(2027, 1, 15)))

    private fun assertDay(date: LocalDate) {
        assertNull(state.sheet)
        assertEquals(CalendarView.Day, state.nav.view)
        assertEquals(date, state.nav.focus)
        assertTrue(state.handlesBack)
    }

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
            assertDay(LocalDate(2027, 2, 3))
            state.sheet = Sheet.Editor(state.nav.focus)
            state.openDay(LocalDate(2028, 6, 9))
            scene.run(2516, 5000)
            assertEquals(YearMonth(2028, 6), state.deck.month)
            assertDay(LocalDate(2028, 6, 9))
            state.back()
            scene.run(5016, 5600)
            assertEquals(CalendarView.Month, state.nav.view)
            assertEquals(YearMonth(2028, 6), state.deck.month)
            assertFalse(state.handlesBack)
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
            assertDay(LocalDate(2027, 1, 14))
            state.back()
            scene.run(1216, 2000)
            val page = Size(540f, 1200f)
            val room = PageRoom(page, Rect(0f, 0f, page.width, page.height - 60 * 1.3f), sideBySide = false)
            val facts = state.app.themes.artFacts(state.app.themes.pack("doodle"), YearMonth(2027, 1))
            val tap = CardLayout.geometry(room, rows = 5, monthNumber = 1, rightToLeft = false, facts).grid.cellRect(column = 3, row = 2).center
            scene.sendPointerEvent(PointerEventType.Press, tap, timeMillis = 2000, type = PointerType.Touch)
            scene.run(2016, 2064)
            scene.sendPointerEvent(PointerEventType.Release, tap, timeMillis = 2064, type = PointerType.Touch)
            scene.run(2080, 2600)
            assertDay(LocalDate(2027, 1, 14))
            assertEquals(emptyMap(), state.app.events.contents.value.stickers)
        }
    }

    @Test
    fun aDayAskedForBeforeTheFirstFrameIsShown() {
        Locale.setDefault(Locale.UK)
        state.openDay(LocalDate(2026, 11, 30))
        var shown = false
        ImageComposeScene(540, 1200, Density(1.3f)) { App(state, onPictureShown = { shown = true }) }.use { scene ->
            scene.run(0, 2500)
            assertEquals(YearMonth(2026, 11), state.deck.month)
            assertDay(LocalDate(2026, 11, 30))
            assertTrue(shown)
        }
    }
}
