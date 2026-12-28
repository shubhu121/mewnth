package app.mewnth

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class StickerDragTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aStickerLandsOnTheDateWhereTheFingerLifts() {
        Locale.setDefault(Locale.UK)
        for (theme in listOf("doodle", "meadow", "peekaboo", "riso", "pantry")) for (day in listOf(1, 12, 30, 31)) {
            val app = Mewnth(TestPlatform())
            app.settings.setTheme(theme)
            val state = CalendarState(app, fixedClock(LocalDate(2027, 5, 15)))
            state.stickerTrayOpen = true
            // May 2027 has six weeks when they start on a Monday, so its last days are the lowest a date can be.
            runDesktopComposeUiTest(width = 720, height = 1560) {
                setContent { App(state) }
                waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("31 May", substring = true)).fetchSemanticsNodes().isNotEmpty() }
                val target = onNode(hasContentDescription(" $day May", substring = true)).fetchSemanticsNode().boundsInRoot.center
                val sticker = onNode(hasContentDescription(app.themes.pack(theme).stickers.first().substringAfter('/').substringBefore('.')))
                val origin = sticker.fetchSemanticsNode().boundsInRoot.topLeft
                sticker.performTouchInput {
                    val from = center
                    down(from)
                    for (step in 1..6) moveTo(from + (target - origin - from) * (step / 8f))
                    updatePointerTo(0, target - origin)
                    up()
                }
                waitUntil(timeoutMillis = 5_000) { app.events.contents.value.stickers.isNotEmpty() }
            }
            assertEquals(listOf(LocalDate(2027, 5, day)), app.events.contents.value.stickers.keys.toList(), theme)
        }
    }
}
