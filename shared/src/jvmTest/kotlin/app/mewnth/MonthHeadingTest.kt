package app.mewnth

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import app.mewnth.data.ThemeLibrary
import app.mewnth.model.MonthGrid
import app.mewnth.render.MonthScene
import app.mewnth.render.PageRoom
import app.mewnth.render.layoutFor
import app.mewnth.theme.LayoutKind
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.MonthHeading
import app.mewnth.ui.measureMonthHeading
import app.mewnth.ui.rememberMonthHeading
import app.mewnth.ui.rememberTypeCase
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MonthHeadingTest {
    private val phone = PageRoom(Size(720f, 1560f), Rect(0f, 56f, 720f, 1413f), false)

    @Test
    fun everyPrintedMonthKeepsSeparateTargetsInsideTheTitle() {
        ImageComposeScene(1, 1) {}.use { it.render() }
        val resolver = createFontFamilyResolver()
        val rooms = listOf(
            phone,
            PageRoom(Size(640f, 720f), Rect(0f, 48f, 640f, 504f), false),
            PageRoom(Size(1560f, 720f), Rect(60f, 42f, 1512f, 573f), true),
        )
        val languages = listOf(Locale.UK to false, Locale.US to true, Locale.forLanguageTag("ar-EG") to true)
        val themes = ThemeLibrary(TestPlatform())
        for ((language, rtl) in languages) for (id in themes.ids) {
            val pack = themes.pack(id)
            val locale = TestPlatform(language).locale()
            val type = themes.typeCase(pack, resolver, Density(1.75f), if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr)
            for (index in 1..12) for (room in rooms) {
                val month = YearMonth(2028, index)
                val grid = MonthGrid(month, locale.firstDayOfWeek)
                val scene = MonthScene(grid, pack.layout, pack.style(month), locale, null, rtl)
                val page = layoutFor(pack.layout).geometry(room, grid.rows, index, rtl, themes.artFacts(pack, month))
                val areas = measureMonthHeading(scene, page.title, type, Size(84f, 84f))
                val where = "$id $language $month ${room.page} $areas"
                val targets = listOfNotNull(areas.month, areas.year, areas.number)
                assertEquals(pack.layout == LayoutKind.Postcard, areas.number != null, where)
                for (target in targets) {
                    assertFalse(target.isEmpty, where)
                    assertEquals(target, target.intersect(page.title), where)
                    assertTrue(targets.none { it !== target && it.overlaps(target) }, where)
                }
                val yearOnLeft = when (pack.layout) {
                    LayoutKind.Strip -> index in listOf(1, 2, 8, 10)
                    LayoutKind.Postcard, LayoutKind.Stand -> language.language == "ar"
                    else -> rtl
                }
                assertEquals(yearOnLeft, areas.year.center.x < areas.month.center.x, where)
                val events = mutableListOf<String>()
                val heading = MonthHeading(scene, areas, { events += "month" }, { events += "year" })
                assertTrue(heading.tap(areas.month.center), where)
                assertTrue(heading.tap(areas.year.center), where)
                areas.number?.let { assertTrue(heading.tap(it.center), where) }
                assertEquals(if (areas.number == null) listOf("month", "year") else listOf("month", "year", "month"), events, where)
                assertFalse(heading.tap(page.grid.dayRect(grid, month.lastDay).center), where)
                assertFalse(heading.tap(Offset(page.grid.left, page.grid.weekdayCenter)), where)
                assertFalse(heading.tap(Offset(room.clear.left, room.clear.top)), where)
            }
        }
    }

    @Test
    fun tapsAndAccessibilityAgreeAtThePaintedLetters() {
        data class Print(val id: String, val index: Int, val name: Offset, val year: Offset, val rtl: Boolean = false)
        val examples = listOf(
            Print("doodle", 5, Offset(107f, 691f), Offset(610f, 691f)),
            Print("meadow", 5, Offset(480f, 722f), Offset(610f, 722f)),
            Print("peekaboo", 9, Offset(263f, 640f), Offset(561f, 640f)),
            Print("riso", 9, Offset(416f, 682f), Offset(652f, 678f)),
            Print("pantry", 2, Offset(320f, 711f), Offset(106f, 818f)),
            Print("pantry", 5, Offset(322f, 172f), Offset(600f, 285f)),
            Print("meadow", 6, Offset(235f, 728f), Offset(100f, 729f), true),
            Print("riso", 1, Offset(483f, 692f), Offset(62f, 682f), true),
        )
        val themes = ThemeLibrary(TestPlatform())
        var print by mutableStateOf(examples.first())
        val calls = mutableListOf<String>()
        runDesktopComposeUiTest(width = 720, height = 1560) {
            setContent {
                val rtl = print.rtl
                Screen.Phone.Frame(if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    val pack = themes.pack(print.id)
                    val locale = TestPlatform(if (rtl) Locale.forLanguageTag("ar-EG") else Locale.UK).locale()
                    val month = YearMonth(2027, print.index)
                    val grid = MonthGrid(month, locale.firstDayOfWeek)
                    val scene = MonthScene(grid, pack.layout, pack.style(month), locale, null, rtl)
                    val page = layoutFor(pack.layout).geometry(phone, grid.rows, print.index, rtl, themes.artFacts(pack, month))
                    val heading = rememberMonthHeading(scene, page, rememberTypeCase(themes, pack), { calls += "month" }, { calls += "year" })
                    val currentHeading by rememberUpdatedState(heading)
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures { if (!currentHeading.tap(it)) calls += "outside" }
                    }) {
                        heading.Semantics("Choose month", "Show year")
                    }
                }
            }
            for (example in examples) {
                runOnIdle { print = example }
                val locale = TestPlatform(if (example.rtl) Locale.forLanguageTag("ar-EG") else Locale.UK).locale()
                fun check(label: String, point: Offset, event: String) {
                    val node = onNode(hasContentDescription(label))
                    val target = node.fetchSemanticsNode()
                    assertEquals(Role.Button, target.config[SemanticsProperties.Role])
                    assertTrue(point in target.boundsInRoot, "$example $label $point ${target.boundsInRoot}")
                    node.performSemanticsAction(SemanticsActions.OnClick)
                    onRoot().performTouchInput { click(point) }
                    waitForIdle()
                    assertEquals(listOf(event, event), calls)
                    calls.clear()
                }
                check(locale.monthName(example.index), example.name, "month")
                check(locale.number(2027), example.year, "year")
                if (example.id == "meadow") {
                    check(locale.number(example.index, 2), Offset(if (example.rtl) 605f else 112f, 689f), "month")
                    onRoot().performTouchInput { click(Offset(350f, 700f)) }
                    waitForIdle()
                    assertEquals(listOf("outside"), calls)
                    calls.clear()
                }
            }
        }
    }

    @Test
    fun overlayLeavesTheRealDeckInChargeOfSwipesAndArmedDateTaps() {
        val app = Mewnth(TestPlatform())
        val date = LocalDate(2027, 5, 15)
        val state = CalendarState(app, fixedClock(date))
        val pack = app.themes.pack("doodle")
        val locale = app.platform.locale()
        val grid = MonthGrid(state.deck.month, locale.firstDayOfWeek)
        val scene = MonthScene(grid, pack.layout, pack.style(grid.month), locale, date)
        val page = layoutFor(pack.layout).geometry(phone, grid.rows, 5, false, app.themes.artFacts(pack, grid.month))
        runDesktopComposeUiTest(width = 720, height = 1560) {
            setContent {
                Screen.Phone.Frame {
                    Box(Modifier.fillMaxSize()) {
                        App(state)
                        val heading = rememberMonthHeading(scene, page, rememberTypeCase(app.themes, pack), { error("month") }, { error("year") })
                        heading.Semantics("Choose month", "Show year")
                    }
                }
            }
            val sticker = "doodle/${pack.stickers.first()}"
            runOnIdle { state.hand.picked = sticker }
            onRoot().performTouchInput { click(page.grid.dayRect(grid, date).center) }
            waitUntil(timeoutMillis = 5_000) { app.events.contents.value.stickers[date]?.image == sticker }
            assertEquals(null, state.sheet)
            onRoot().performTouchInput { swipe(Offset(603f, 689f), Offset(20f, 689f), 350) }
            mainClock.advanceTimeBy(1500)
            waitForIdle()
            assertEquals(YearMonth(2027, 6), state.deck.month)
        }
    }
}
