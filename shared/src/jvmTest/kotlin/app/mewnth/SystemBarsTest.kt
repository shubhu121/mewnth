package app.mewnth

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.use
import app.mewnth.render.contrast
import app.mewnth.render.suitsDarkIcons
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.SystemBars
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SystemBarsTest {
    @Test
    fun navigationIconsStandOutOnEveryPaper() {
        val themes = Mewnth(TestPlatform()).themes
        for (id in themes.ids) themes.pack(id).months.forEachIndexed { month, style ->
            val icon = if (suitsDarkIcons(style.paper)) Color(0x99000000).compositeOver(style.paper) else Color.White
            val ratio = contrast(icon, style.paper)
            assertTrue(ratio >= 3f, "$id ${month + 1}: $ratio")
        }
    }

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
