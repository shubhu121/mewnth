package app.mewnth

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.Sheet
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemePickerTest {
    @OptIn(ExperimentalTestApi::class)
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
                preview.assertIsDisplayed().performClick()
                waitForIdle()
                onNode(hasText("Use Meadow")).assertIsDisplayed().performClick()
                waitForIdle()
            }
            assertEquals("meadow", app.settings.state.value.themeId, "$width by $height at $text")
        }
    }
}
