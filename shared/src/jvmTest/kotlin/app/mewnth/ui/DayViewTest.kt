package app.mewnth.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import app.mewnth.Screen
import app.mewnth.TestPlatform
import app.mewnth.data.PlacedSticker
import app.mewnth.data.ThemeLibrary
import app.mewnth.fixedClock
import app.mewnth.model.Occurrence
import app.mewnth.model.yearMonth
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalTestApi::class)
class DayViewTest {
    private val date = LocalDate(2026, 12, 31)
    private val tomorrow = LocalDate(2027, 1, 1)
    private val themes = ThemeLibrary(TestPlatform())
    private val work = Occurrence.Source.Device("studio", "Studio")
    private val busy = List(11) { event("Session %02d".format(it), 720, 780) }
    private val holiday = event("New Year’s Eve", null, null)
    private val lunch = event("Lunch with Mira", 780, 850).copy(note = "Riverside café")
    private val meeting = event("Design review", 600, 690).copy(source = work, color = 0xFF297863.toInt(), note = "Room 204")
    private val plans = listOf(
        holiday, meeting, lunch, event("Team check-in", 570, 630), event("Postcards", 720, 750),
        event("Pottery class", 900, 990), event("Dinner", 1200, 1260),
    )
    private var edit: Occurrence? = null
    private var added: Pair<LocalDate, Int>? = null
    private var day: LocalDate? = null
    private var step: Int? = null
    private var action = ""
    private var clockOffset = -18.minutes

    private fun event(title: String, from: Int?, to: Int?) =
        Occurrence(Occurrence.Source.Mewnth(3), title, "", date, from, date, to)

    @Composable
    private fun Page(
        theme: String = "doodle",
        events: List<Occurrence> = plans,
        weekStart: DayOfWeek = DayOfWeek.MONDAY,
        today: LocalDate = date,
        sticker: Boolean = false,
        language: Locale = Locale.UK,
        dark: Boolean = false,
        modifier: Modifier = Modifier,
    ) {
        val pack = themes.pack(theme)
        val locale = TestPlatform(language).locale()
        val stickers = if (sticker) mapOf(date to PlacedSticker(date, "doodle/stickers/bloom.webp", 9f)) else emptyMap()
        val scene = rememberScene(date.yearMonth, pack, themes, locale, weekStart, today, events, stickers)
        MewnthTheme(scene.style, rememberTypeCase(themes, pack), dark) {
            DayView(
                date, scene, pack, themes, events,
                onDayClick = { day = it },
                onStep = { step = it },
                onMonth = { action = "month" },
                onYear = { action = "year" },
                onEdit = { edit = it },
                onAddAt = { day, minute -> added = day to minute },
                onStickers = { action = "stickers" },
                modifier = modifier,
                clock = object : Clock {
                    override fun now() = fixedClock(today).now() + clockOffset
                },
            )
        }
    }

    @Test
    fun eventsOpenTheirOwnActionsAndDoNotCreateEventsBeneathThem() {
        val screen = Screen.Phone
        runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            setContent { screen.Frame { Page() } }
            val phone = onNode(hasContentDescription(meeting.title, substring = true))
            val overlap = onNode(hasContentDescription("Team check-in", substring = true))
            assertTrue(!phone.fetchSemanticsNode().boundsInRoot.overlaps(overlap.fetchSemanticsNode().boundsInRoot))
            phone.assertHasClickAction().performTouchInput { click() }
            onNode(hasText("Room 204")).assertIsDisplayed()
            onNode(hasText("Studio")).assertIsDisplayed()
            assertNull(edit)
            onNode(hasText("Close")).performClick()
            onNode(hasContentDescription(lunch.title, substring = true)).performTouchInput { click() }
            assertEquals(lunch, edit)
            onNode(hasContentDescription(holiday.title, substring = true)).performClick()
            assertEquals(holiday, edit)
            assertNull(added)
        }
    }

    @Test
    fun theCurrentMinuteUpdatesWithoutResettingTheSchedule() {
        clockOffset += 59.seconds
        runDesktopComposeUiTest(width = 720, height = 1560) {
            setContent { Screen.Phone.Frame { Page() } }
            onNode(hasContentDescription("11:42")).assertIsDisplayed()
            val evening = onNode(hasContentDescription("New event, 23:30"))
            evening.performScrollTo()
            runOnIdle { clockOffset += 1.seconds }
            mainClock.advanceTimeBy(1_100)
            onNode(hasContentDescription("11:42")).assertDoesNotExist()
            onNode(hasContentDescription("11:43")).assertExists()
            evening.assertIsDisplayed()
        }
    }

    @Test
    fun emptyHoursAtBothEndsOfTheDayUseTheFocusedDate() {
        runDesktopComposeUiTest(width = 720, height = 1280) {
            setContent { Screen.Phone.Frame { Page(events = emptyList(), today = tomorrow) } }
            onNode(hasText("Nothing written here yet.")).assertIsDisplayed()
            onNode(hasContentDescription("11:42")).assertDoesNotExist()
            for ((time, minute) in listOf("00:00" to 0, "23:30" to 1410, "08:30" to 510)) {
                onNode(hasContentDescription("New event, $time")).performScrollTo().performTouchInput { click() }
                assertEquals(date to minute, added)
            }
        }
    }

    @Test
    fun anAllDaySwipeBrowsesEventsInsteadOfChangingDates() {
        val first = event("A long all-day workshop with friends", null, null)
        val second = event("Birthday", null, null)
        runDesktopComposeUiTest(width = 720, height = 1560) {
            setContent { Screen.Phone.Frame { Page(events = listOf(first, second)) } }
            onNode(hasContentDescription(first.title, substring = true)).performTouchInput { swipeLeft() }
            onNode(hasContentDescription(second.title, substring = true)).assertIsDisplayed().performTouchInput { click() }
            assertEquals(second, edit)
            assertNull(step)
        }
    }

    @Test
    fun crowdedHoursOfferAListInsteadOfTinyTargets() {
        runDesktopComposeUiTest(width = 720, height = 1560) {
            setContent { Screen.Phone.Frame { Page(events = busy) } }
            onNode(hasContentDescription("events: 9")).assertIsDisplayed().performClick()
            onNode(hasContentDescription("Session 10", substring = true)).performScrollTo().performClick()
            assertEquals(busy.last(), edit)
            assertNull(added)
        }
    }

    @Test
    fun aFirstLoadCanRevealLateEventsButEditsDoNotPullTheUserAway() {
        val late = event("Midnight show", 1439, 1439)
        var events by mutableStateOf(emptyList<Occurrence>())
        runDesktopComposeUiTest(width = 720, height = 1560) {
            setContent { Screen.Phone.Frame { Page(events = events, today = tomorrow) } }
            onNode(hasText("Nothing written here yet.")).assertIsDisplayed()
            runOnIdle { events = listOf(late) }
            onNode(hasContentDescription("Midnight show", substring = true)).assertIsDisplayed().performTouchInput { click() }
            assertEquals(late, edit)
            val early = onNode(hasContentDescription("New event, 00:00"))
            early.performScrollTo().assertIsDisplayed()
            runOnIdle { events = listOf(late, lunch) }
            early.assertIsDisplayed()
        }
    }

    @Test
    fun navigationKeepsWeekOrderAcrossNewYearAndRespectsDirection() {
        for (direction in LayoutDirection.entries) {
            val rtl = direction == LayoutDirection.Rtl
            val weekStart = if (rtl) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
            runDesktopComposeUiTest(width = 720, height = 1560) {
                setContent { Screen.Phone.Frame(direction) { Page(weekStart = weekStart, sticker = true) } }
                onNode(hasContentDescription("11:42")).assertIsDisplayed()
                onNode(hasContentDescription("31 December", substring = true) and isSelected()).assertIsSelected()
                val first = onNode(hasContentDescription(if (rtl) "Sunday 27 December" else "Monday 28 December"))
                val jan = onNode(hasContentDescription("Friday 1 January"))
                assertEquals(rtl, first.fetchSemanticsNode().boundsInRoot.left > jan.fetchSemanticsNode().boundsInRoot.left)
                jan.performClick()
                assertEquals(tomorrow, day)
                onNode(hasContentDescription("December")).performClick()
                assertEquals("month", action)
                onNode(hasContentDescription("2026")).performClick()
                assertEquals("year", action)
                onNode(hasContentDescription("Stickers, Thursday 31 December")).performClick()
                assertEquals("stickers", action)
                step = null
                val morning = onNode(hasContentDescription("New event, 09:30"))
                morning.assertIsDisplayed()
                onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.35f) }
                morning.assertIsNotDisplayed()
                assertNull(step)
                onRoot().performTouchInput { swipeLeft() }
                assertEquals(if (rtl) -1 else 1, step)
                assertNull(added)
            }
        }
    }

    @Test
    fun compactLargeTextAndLandscapeKeepDateAndScheduleSeparate() {
        for (theme in themes.ids) for (screen in Screen.All.filter { it.name in setOf("split", "landscape", "narrow") }) {
            runDesktopComposeUiTest(width = screen.width, height = screen.height) {
                setContent { screen.Frame { Page(theme, modifier = Modifier.padding(bottom = 60.dp)) } }
                val dateBox = onNode(isSelected()).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                val hour = onNode(hasContentDescription("New event, 12:00")).performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                val allDay = onNode(hasContentDescription(holiday.title, substring = true)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertTrue(dateBox.bottom <= allDay.top && allDay.bottom <= hour.top + 1, "$theme ${screen.name}")
            }
        }
    }

    @Test
    fun renderDays() {
        if (System.getenv("MEWNTH_RENDER_DAY") == null) return
        val out = File("build/renders/day").apply { mkdirs() }
        fun shot(name: String, screen: Screen = Screen.Phone, content: @Composable () -> Unit) {
            screen.scene(content).use { scene ->
                repeat(7) {
                    scene.render(it * 100_000_000L)
                    Thread.sleep(25)
                }
                val image = scene.render(800_000_000L)
                File(out, "$name.png").writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
            }
        }
        for (id in themes.ids) shot(id) { Page(id) }
        shot("empty") { Page("peekaboo", emptyList(), today = tomorrow, sticker = true) }
        shot("busy") { Page("riso", busy) }
        shot("overnight") {
            Page("pantry", listOf(event("Night train", 1390, 90).copy(endDate = tomorrow)), today = tomorrow)
        }
        for (screen in Screen.All - Screen.Phone) shot(screen.name, screen) {
            Page("meadow", language = Locale.US, dark = screen.name == "landscape")
        }
    }
}
