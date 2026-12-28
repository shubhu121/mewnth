package app.mewnth

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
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
        val app = Mewnth(TestPlatform())
        val lost = app.themes.ids.flatMap { id -> (1..12).flatMap { month -> lostIcons(app, id, month) } }
        assertEquals(emptyList(), lost)
    }

    @Test
    fun navigationButtonsStandOutBesideADarkStickerTray() {
        val app = Mewnth(TestPlatform())
        val lost = app.themes.ids.flatMap { id -> listOf(1, 8, 12).flatMap { month -> lostIcons(app, id, month, darkTray = true) } }
        assertEquals(emptyList(), lost)
    }

    /** Draws a month in wide windows, and lists the system bars with a part on which their icons cannot be seen. */
    @OptIn(InternalComposeUiApi::class)
    private fun lostIcons(app: Mewnth, theme: String, month: Int, darkTray: Boolean = false): List<String> {
        val upright = Screen("tablet", 1280, 800, 1f, statusBar = 24, navigationBar = 48, buttonsBottom = 48)
        val buttonsLeft = Screen("phone, buttons left", 860, 400, 1f, statusBar = 24, navigationBar = 0, buttonsLeft = 48)
        val buttonsRight = Screen("phone, buttons right", 860, 400, 1f, statusBar = 24, navigationBar = 0, buttonsRight = 48)
        app.settings.setTheme(theme)
        return listOf(upright, buttonsLeft, buttonsRight).flatMap { screen ->
            var bars: SystemBars? = null
            val state = CalendarState(app, fixedClock(LocalDate(2027, month, 15)))
            if (darkTray) state.openStickerTray()
            screen.scene {
                CompositionLocalProvider(LocalSystemTheme provides if (darkTray) SystemTheme.Dark else SystemTheme.Light) {
                    App(state, onSystemBars = { bars = it })
                }
            }.use { scene ->
                var image = scene.render(0)
                repeat(40) {
                    image = scene.render((it + 1) * 16_000_000L)
                    Thread.sleep(2)
                }
                val shown = checkNotNull(bars)
                val pixels = image.toComposeImageBitmap().toPixelMap()
                fun isLost(light: Boolean, across: IntRange, down: IntRange) = (across step 20).any { x ->
                    (down step 12).any { y ->
                        val page = pixels[x, y]
                        contrast(if (light) Color(0x99000000).compositeOver(page) else Color.White, page) < 2.5f
                    }
                }
                val buttons = when (screen) {
                    upright -> isLost(shown.lightAtBottom, 0 until 1280, 756..796)
                    buttonsLeft -> isLost(shown.lightAtBottom, 4..44, 30..396)
                    else -> isLost(shown.lightAtBottom, 816..856, 30..396)
                }
                listOfNotNull(
                    "$theme $month ${screen.name}: status bar".takeIf { isLost(shown.lightAtTop, 0 until screen.width, 6..18) },
                    "$theme $month ${screen.name}: buttons".takeIf { buttons },
                )
            }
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
