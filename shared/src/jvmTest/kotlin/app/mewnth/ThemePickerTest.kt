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

class ThemePickerTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aThemeCanBeChosenOnAShortWideScreen() {
        Locale.setDefault(Locale.UK)
        val app = Mewnth(TestPlatform())
        val state = CalendarState(app, fixedClock(LocalDate(2027, 1, 15)))
        state.sheet = Sheet.Themes
        runDesktopComposeUiTest(width = 800, height = 360) {
            setContent { App(state) }
            waitForIdle()
            onNode(hasContentDescription("Meadow")).performClick()
            waitForIdle()
            onNode(hasText("Use Meadow")).assertIsDisplayed().performClick()
            waitForIdle()
        }
        assertEquals("meadow", app.settings.state.value.themeId)
    }
}
