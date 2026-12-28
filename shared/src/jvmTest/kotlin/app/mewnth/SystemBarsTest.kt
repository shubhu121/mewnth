package app.mewnth

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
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
    fun iconsStandOutAcrossTheWholeBarInWideWindows() {
        val windows = listOf(
            Screen("tablet", 1280, 800, 1f, statusBar = 24, navigationBar = 48, buttonsBottom = 48),
            Screen("turned phone", 860, 400, 1f, statusBar = 24, navigationBar = 0, buttonsLeft = 48),
        )
        val app = Mewnth(TestPlatform())
        val lost = mutableSetOf<String>()
        for (screen in windows) for (id in app.themes.ids) for (month in 1..12) {
            app.settings.setTheme(id)
            var bars: SystemBars? = null
            val state = CalendarState(app, fixedClock(LocalDate(2027, month, 15)))
            screen.scene { App(state, onSystemBars = { bars = it }) }.use { scene ->
                var image = scene.render(0)
                repeat(30) {
                    image = scene.render((it + 1) * 16_000_000L)
                    Thread.sleep(2)
                }
                val shown = checkNotNull(bars)
                val pixels = image.toComposeImageBitmap().toPixelMap()
                fun check(bar: String, light: Boolean, across: IntRange, down: IntRange) {
                    for (x in across step 20) for (y in down step 12) {
                        val page = pixels[x, y]
                        val icon = if (light) Color(0x99000000).compositeOver(page) else Color.White
                        if (contrast(icon, page) < 2.5f) lost += "$id $month ${screen.name} $bar"
                    }
                }
                check("status bar", shown.lightAtTop, 0 until screen.width, 6..18)
                if (screen.name == "tablet") check("buttons", shown.lightAtBottom, 0 until screen.width, 756..796)
                else check("buttons", shown.lightAtBottom, 4..44, 30..396)
            }
        }
        assertEquals(emptySet(), lost)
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
