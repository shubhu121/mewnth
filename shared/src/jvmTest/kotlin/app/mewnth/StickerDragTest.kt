package app.mewnth

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.mewnth.render.layoutFor
import app.mewnth.theme.LayoutKind
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class StickerDragTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun aStickerLandsOnTheDateWhereTheFingerLifts() {
        Locale.setDefault(Locale.UK)
        val app = Mewnth(TestPlatform())
        val state = CalendarState(app, fixedClock(LocalDate(2027, 1, 15)))
        state.stickerTrayOpen = true
        val density = 1.75f
        val geometry = layoutFor(LayoutKind.Card).geometry(Size(720f, 1600f - 76 * density), rows = 5, monthNumber = 1, rightToLeft = false)
        // January 2027 starts on a Friday, so with Monday first the 12th is in the second column of the third row.
        val target = geometry.grid.cellRect(column = 1, row = 2).center + geometry.page.topLeft

        ImageComposeScene(720, 1600, Density(density)) { App(state) }.use { scene ->
            var time = 0L
            fun frames(count: Int) = repeat(count) {
                scene.render(time * 1_000_000)
                time += 16
                Thread.sleep(2)
            }
            fun touch(type: PointerEventType, at: Offset) =
                scene.sendPointerEvent(type, at, timeMillis = time, type = PointerType.Touch)
            frames(60)
            val sticker = Offset(52 * density, 1600 - 50 * density)
            touch(PointerEventType.Press, sticker)
            frames(2)
            for (step in 1..6) {
                touch(PointerEventType.Move, sticker + (target - sticker) * (step / 8f))
                frames(1)
            }
            touch(PointerEventType.Release, target)
            frames(40)
        }
        assertEquals(listOf(LocalDate(2027, 1, 12)), app.events.contents.value.stickers.keys.toList())
    }
}
