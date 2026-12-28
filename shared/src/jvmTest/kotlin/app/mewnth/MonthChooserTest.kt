package app.mewnth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.data.ThemeLibrary
import app.mewnth.model.yearMonth
import app.mewnth.ui.MewnthTheme
import app.mewnth.ui.MonthChooser
import app.mewnth.ui.rememberTypeCase
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class MonthChooserTest {
    @Test
    fun choosingAMonthUsesTheFocusedYearAndKeepsTodayDistinct() {
        val platform = TestPlatform()
        val themes = ThemeLibrary(platform)
        val pack = themes.pack("doodle")
        val locale = platform.locale()
        var focus by mutableStateOf(LocalDate(2028, 1, 31))
        val picks = mutableListOf<YearMonth>()
        var years = 0
        var dismissals = 0
        runDesktopComposeUiTest(width = 720, height = 1560) {
            setContent {
                Screen.Phone.Frame {
                    MewnthTheme(pack.style(focus.yearMonth), rememberTypeCase(themes, pack), false) {
                        MonthChooser(
                            focus, LocalDate(2028, 9, 2), pack, themes, locale, "Show year",
                            onMonthClick = { picks += it },
                            onYearClick = { years++ },
                            onClose = { dismissals++ },
                        )
                    }
                }
            }
            onNode(hasContentDescription("January")).assertIsSelected()
            onNode(hasContentDescription("September") and hasStateDescription("Today")).assertIsDisplayed()
            onNode(hasContentDescription("February")).performClick()
            assertEquals(listOf(YearMonth(2028, 2)), picks)
            assertEquals(LocalDate(2028, 1, 31), focus)
            runOnIdle { focus = LocalDate(2028, 2, 29) }
            onNode(hasContentDescription("February")).assertIsSelected()
            onNode(hasContentDescription("December")).performClick()
            runOnIdle { focus = LocalDate(2027, 12, 31) }
            onNode(hasContentDescription("December")).assertIsSelected()
            assertTrue(onAllNodes(hasStateDescription("Today")).fetchSemanticsNodes().isEmpty())
            onNode(hasContentDescription("January")).performClick()
            onNode(hasText("2027") and hasClickAction()).performClick()
            onNode(hasContentDescription("Close")).performClick()
            assertEquals(listOf(YearMonth(2028, 2), YearMonth(2028, 12), YearMonth(2027, 1)), picks)
            assertEquals(1, years)
            assertEquals(1, dismissals)
        }
    }

    @Test
    fun theRealSheetFitsTwelveLargeTargetsInPortraitCompactAndLandscape() {
        val windows = listOf("phone", "narrow", "split", "landscape", "large-text")
        val themes = ThemeLibrary(TestPlatform())
        for ((id, name) in themes.ids.zip(windows)) {
            val screen = Screen.All.first { it.name == name }
            val rtl = name == "large-text"
            val locale = TestPlatform(if (rtl) Locale.forLanguageTag("ar-EG") else Locale.UK).locale()
            val pack = themes.pack(id)
            val focus = LocalDate(2028, 2, 29)
            var chosen: YearMonth? = null
            runDesktopComposeUiTest(width = screen.width, height = screen.height) {
                setContent {
                    screen.Frame(if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        MewnthTheme(pack.style(focus.yearMonth), rememberTypeCase(themes, pack), rtl) {
                            val sheet = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
                            ModalBottomSheet(onDismissRequest = {}, sheetState = sheet) {
                                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
                                    MonthChooser(focus, focus, pack, themes, locale, "Show year", { chosen = it }, {}, {})
                                }
                            }
                        }
                    }
                }
                mainClock.advanceTimeBy(1_000)
                waitForIdle()
                val targets = (1..12).map { index ->
                    val option = onNode(hasContentDescription(locale.monthName(index)) and hasClickAction())
                    val node = option.assertIsDisplayed().fetchSemanticsNode()
                    assertEquals(index == 2, node.config[SemanticsProperties.Selected])
                    val bounds = node.boundsInRoot
                    assertTrue(bounds.width >= 48 * screen.density - 1 && bounds.height >= 48 * screen.density - 1, "$name $index $bounds")
                    bounds
                }
                assertEquals(rtl, targets.first().left > targets[1].left)
                assertTrue(targets.indices.all { a -> targets.indices.none { b -> a != b && targets[a].overlaps(targets[b]) } })
                onNode(hasContentDescription(locale.monthName(12))).performClick()
                assertEquals(YearMonth(2028, 12), chosen)
            }
        }
    }

    @Test
    fun aShorterWindowCanScrollToDecember() {
        val screen = Screen("tiny", 480, 380, 2f, fontScale = 1.6f)
        val platform = TestPlatform(Locale.FRANCE)
        val themes = ThemeLibrary(platform)
        val pack = themes.pack("pantry")
        val focus = LocalDate(2027, 10, 31)
        var chosen: YearMonth? = null
        runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            setContent {
                screen.Frame {
                    MewnthTheme(pack.style(focus.yearMonth), rememberTypeCase(themes, pack), false) {
                        MonthChooser(focus, focus, pack, themes, platform.locale(), "Show year", { chosen = it }, {}, {})
                    }
                }
            }
            onNode(hasContentDescription(platform.locale().monthName(12))).performScrollTo().assertIsDisplayed().performClick()
            assertEquals(YearMonth(2027, 12), chosen)
        }
    }
}
