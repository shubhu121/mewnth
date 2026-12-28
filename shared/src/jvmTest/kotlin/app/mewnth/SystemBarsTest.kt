package app.mewnth

import androidx.compose.ui.use
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.SystemBars
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SystemBarsTest {
    @Test
    fun barsFollowThePageAndTheTrayOverIt() {
        val app = Mewnth(TestPlatform())
        val state = CalendarState(app, fixedClock(LocalDate(2026, 12, 15)))
        var bars: SystemBars? = null
        Screen.Phone.scene { App(state, onSystemBars = { bars = it }) }.use { scene ->
            var time = 0L
            fun settle() = repeat(20) {
                scene.render(time)
                time += 16_000_000
                Thread.sleep(2)
            }
            settle()
            assertEquals(SystemBars(lightAtTop = false, lightAtBottom = false), bars, "Doodle's December is a red page")
            state.openStickerTray()
            settle()
            assertEquals(SystemBars(lightAtTop = false, lightAtBottom = true), bars, "the tray is light")
            state.closeStickerTray()
            app.settings.setTheme("riso")
            settle()
            assertEquals(SystemBars(lightAtTop = true, lightAtBottom = false), bars, "a cream print over dark red dates")
        }
    }
}
