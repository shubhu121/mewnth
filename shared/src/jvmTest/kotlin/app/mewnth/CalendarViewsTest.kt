package app.mewnth

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Occurrence
import app.mewnth.model.Repeat
import app.mewnth.model.yearMonth
import app.mewnth.platform.DeviceCalendars
import app.mewnth.platform.Platform
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.CalendarView
import app.mewnth.ui.Sheet
import app.mewnth.widget.WidgetSource
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock

@OptIn(ExperimentalTestApi::class)
class CalendarViewsTest {
    private val start = LocalDate(2027, 12, 31)
    private val leap = LocalDate(2028, 2, 29)

    private fun calendar(
        state: CalendarState,
        screen: Screen = Screen.Phone,
        direction: LayoutDirection = LayoutDirection.Ltr,
        check: ComposeUiTest.() -> Unit,
    ) {
        runDesktopComposeUiTest(width = screen.width, height = screen.height) {
            setContent { screen.Frame(direction) { App(state) } }
            settle()
            check()
        }
    }

    private fun ComposeUiTest.settle() {
        waitForIdle()
        mainClock.advanceTimeBy(400)
        waitForIdle()
    }

    private fun ComposeUiTest.tap(label: String) {
        onNode(hasContentDescription(label)).assertIsDisplayed().assertHasClickAction().performTouchInput { click() }
        settle()
    }

    private fun CalendarState.assertPage(view: CalendarView, date: LocalDate) {
        assertNull(sheet)
        assertEquals(view, nav.view)
        assertEquals(date, nav.focus)
        if (view == CalendarView.Month) {
            assertEquals(date.yearMonth, deck.month)
            assertFalse(deck.isMoving)
        }
    }

    @Test
    fun printedYearToMonthToDayAndBackUsesOneDateInAllFiveThemes() {
        val themes = listOf("doodle", "meadow", "peekaboo", "pantry", "riso")
        val windows = listOf("phone", "landscape", "narrow", "split", "large-text")
        for ((theme, window) in themes.zip(windows)) {
            val app = Mewnth(TestPlatform())
            app.settings.setTheme(theme)
            val direction = if (theme == "riso") LayoutDirection.Rtl else LayoutDirection.Ltr
            val state = CalendarState(app, fixedClock(start))
            calendar(state, Screen.All.first { it.name == window }, direction) {
                tap("2027")
                state.assertPage(CalendarView.Year, start)
                tap("2028")
                onNode(hasContentDescription("February 2028")).performScrollTo()
                tap("February 2028")
                state.assertPage(CalendarView.Month, leap)
                onNode(hasContentDescription("Tuesday 29 February")).assertIsSelected()
                tap("Tuesday 29 February")
                state.assertPage(CalendarView.Day, leap)
                tap("Wednesday 1 March")
                val march = LocalDate(2028, 3, 1)
                state.assertPage(CalendarView.Day, march)
                tap("Back")
                state.assertPage(CalendarView.Month, march)
                runOnIdle { state.back() }
                state.assertPage(CalendarView.Year, march)
                tap("Go to today")
                state.assertPage(CalendarView.Year, start)
                onNode(hasContentDescription("December 2027")).assertIsSelected().assertIsDisplayed()
                runOnIdle { state.back() }
                state.assertPage(CalendarView.Month, start)
                assertFalse(state.handlesBack)
            }
        }
    }

    @Test
    fun chooserSwipesAndAccessibilityTurnsKeepFocusAndCreationInTheSameMonth() {
        val state = CalendarState(Mewnth(TestPlatform()), fixedClock(start))
        calendar(state) {
            tap("December")
            assertEquals(Sheet.Months, state.sheet)
            tap("Close")
            state.assertPage(CalendarView.Month, start)
            tap("December")
            tap("February")
            state.assertPage(CalendarView.Month, LocalDate(2027, 2, 28))
            onRoot().performTouchInput { swipeLeft() }
            settle()
            state.assertPage(CalendarView.Month, LocalDate(2027, 3, 31))
            val previous = onNode(hasContentDescription("Wednesday 31 March")).fetchSemanticsNode()
                .config[SemanticsActions.CustomActions].single { it.label == "Previous month" }
            runOnIdle { previous.action() }
            settle()
            state.assertPage(CalendarView.Month, LocalDate(2027, 2, 28))
            tap("New event")
            assertEquals(Sheet.Editor(state.nav.focus), state.sheet)
            runOnIdle { state.back() }
            settle()
            tap("Go to today")
            state.assertPage(CalendarView.Month, start)
            tap("Today, Friday 31 December")
            onRoot().performTouchInput { swipeLeft() }
            settle()
            state.assertPage(CalendarView.Day, LocalDate(2028, 1, 1))
            onRoot().performTouchInput { swipeUp() }
            state.assertPage(CalendarView.Day, LocalDate(2028, 1, 1))
            tap("Go to today")
            state.assertPage(CalendarView.Day, start)
            tap("December")
            state.assertPage(CalendarView.Month, start)
            runOnIdle { state.back() }
            settle()
            state.assertPage(CalendarView.Day, start)
            tap("2027")
            state.assertPage(CalendarView.Year, start)
            onRoot().performTouchInput { swipeRight() }
            settle()
            state.assertPage(CalendarView.Year, LocalDate(2026, 12, 31))
            runOnIdle { state.back() }
            state.assertPage(CalendarView.Day, LocalDate(2026, 12, 31))
        }
    }

    @Test
    fun placingAnArmedStickerWinsOverOpeningADayAndDateStickersCanBeReplacedAndPeeled() {
        val app = Mewnth(TestPlatform())
        val state = CalendarState(app, fixedClock(start))
        val first = "doodle/${app.themes.pack("doodle").stickers.first()}"
        val other = "doodle/${app.themes.pack("doodle").stickers[1]}"
        val day = LocalDate(2027, 12, 30)
        calendar(state) {
            tap("Stickers")
            onNode(hasContentDescription(first.substringAfterLast('/').substringBefore('.'))).performTouchInput { click() }
            assertEquals(first, state.hand.picked)
            tap("Thursday 30 December")
            waitUntil(timeoutMillis = 5_000) { app.events.contents.value.stickers[day]?.image == first }
            state.assertPage(CalendarView.Month, start)
            assertTrue(state.stickerTrayOpen)
            tap("December")
            assertFalse(state.stickerTrayOpen)
            assertNull(state.hand.picked)
            tap("Close")
            tap("Thursday 30 December")
            state.assertPage(CalendarView.Day, day)
            tap("Stickers, Thursday 30 December")
            assertEquals(Sheet.Stickers(day), state.sheet)
            tap(other.substringAfterLast('/').substringBefore('.'))
            waitUntil(timeoutMillis = 5_000) { app.events.contents.value.stickers[day]?.image == other }
            onNode(hasText("Peel off")).performClick()
            waitUntil(timeoutMillis = 5_000) { app.events.contents.value.stickers.isEmpty() }
            runOnIdle { state.back() }
            state.assertPage(CalendarView.Day, day)
        }
    }

    @Test
    fun anEveningSlotSavesAcrossMidnightAndReopensTheOriginalEditor() {
        val app = Mewnth(TestPlatform())
        val state = CalendarState(app, fixedClock(start))
        state.openDay(leap)
        calendar(state) {
            onNode(hasContentDescription("New event, 23:30")).performScrollTo().performTouchInput { click() }
            settle()
            assertEquals(Sheet.Editor(leap, initialMinute = 1410), state.sheet)
            onNode(hasText("00:30")).assertExists()
            onNode(hasText("1 Mar 2028")).assertExists()
            onAllNodes(hasSetTextAction())[0].performTextInput("Night train")
            onNode(hasText("Save")).performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { app.events.contents.value.events.isNotEmpty() }
            settle()
            state.assertPage(CalendarView.Day, leap)
            val event = app.events.contents.value.events.single()
            assertEquals(leap, event.startDate)
            assertEquals(1410, event.startMinute)
            assertEquals(30, event.endMinute)
            onNode(hasContentDescription("Night train,", substring = true)).performScrollTo().performTouchInput { click() }
            settle()
            val edit = state.sheet as Sheet.Editor
            assertEquals(Occurrence.Source.Mewnth(event.id), edit.occurrence?.source)
            onNode(hasText("Edit event")).assertExists()
        }
    }

    @Test
    fun aSavedEventEndingAtMidnightLeavesTheNextDaysFirstSlotFree() {
        val app = Mewnth(TestPlatform())
        val state = CalendarState(app, fixedClock(start))
        val next = LocalDate(2028, 1, 1)
        state.openDay(start)
        calendar(state) {
            onNode(hasContentDescription("New event, 23:00")).performScrollTo().performTouchInput { click() }
            settle()
            onAllNodes(hasSetTextAction())[0].performTextInput("Countdown")
            onNode(hasText("Save")).performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { app.events.contents.value.events.isNotEmpty() }
            settle()
            onNode(hasContentDescription("Countdown,", substring = true)).performScrollTo().performTouchInput { click() }
            settle()
            onNode(hasText("Edit event")).assertExists()
            onNode(hasText("1 Jan 2028")).assertExists()
            onNode(hasText("00:00")).assertExists()
            runOnIdle { state.back() }
            settle()
            onNode(hasContentDescription("Saturday 1 January", substring = true)).performTouchInput { click() }
            settle()
            state.assertPage(CalendarView.Day, next)
            onNode(hasContentDescription("New event, 00:00")).performScrollTo().performTouchInput { click() }
            settle()
            assertEquals(Sheet.Editor(next, initialMinute = 0), state.sheet)
            onNode(hasContentDescription("Countdown,", substring = true)).assertDoesNotExist()
        }
    }

    @Test
    fun widgetMarksAndUpcomingDoNotIncludeAnExclusiveMidnight() = runBlocking {
        val app = Mewnth(TestPlatform())
        val day = LocalDate(2028, 2, 28)
        app.events.save(CalendarEvent(0, "Late train", "", day, 1380, leap, 0, Repeat.None, null, null))
        val widget = WidgetSource(app).content(null, leap, rightToLeft = false)
        assertEquals(mapOf(day to 1), widget.scene.marks)
        assertTrue(widget.upcoming.isEmpty())
    }

    @Test
    fun allDayUsesOnlyTheSelectedDateUnlessTheUserChoseAnEndDate() {
        val state = CalendarState(Mewnth(TestPlatform()), fixedClock(start))
        state.openDay(leap)
        state.sheet = Sheet.Editor(leap, initialMinute = 1410)
        calendar(state) {
            val allDay = onNode(hasText("All day"))
            allDay.performClick()
            onAllNodes(hasText("29 Feb 2028")).assertCountEquals(2)
            allDay.performClick()
            onNode(hasText("1 Mar 2028")).assertExists()
            onNode(hasText("00:30")).assertExists()
            allDay.performClick()
            onAllNodes(hasSetTextAction())[0].performTextInput("Day off")
            onNode(hasText("Save")).performScrollTo().performClick()
            val store = state.app.events
            waitUntil(timeoutMillis = 5_000) { store.contents.value.events.isNotEmpty() }
            val event = store.contents.value.events.single()
            assertTrue(event.isAllDay)
            assertEquals(leap, event.startDate)
            assertEquals(leap, event.endDate)
        }
    }

    @Test
    fun changesAfterFirstGrantReachTheVisibleDayWithoutSwitchingMonths() {
        val platform = TestPlatform()
        val notifications = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val calendars = object : DeviceCalendars by platform.deviceCalendars {
            var allowed = false
            override fun isAllowed() = allowed
            override suspend fun requestAccess(): Boolean {
                allowed = true
                return true
            }

            override val changes = flow {
                if (allowed) emitAll(notifications) else awaitCancellation()
            }
        }
        val app = Mewnth(object : Platform by platform {
            override val deviceCalendars = calendars
        })
        val state = CalendarState(app, fixedClock(start))
        state.openDay(start)
        calendar(state) {
            tap("Settings")
            onNode(hasText("Calendars on this phone")).performClick()
            settle()
            assertTrue(calendars.allowed)
            assertEquals(1, notifications.subscriptionCount.value)
            runOnIdle { state.back() }
            val holiday = Occurrence(Occurrence.Source.Device("work", "Work"), "Office closed", "", start, null, start, null)
            platform.deviceEvents = listOf(holiday)
            assertTrue(notifications.tryEmit(Unit))
            settle()
            onNode(hasContentDescription("Office closed,", substring = true)).assertIsDisplayed()
            state.assertPage(CalendarView.Day, start)
        }
    }

    @Test
    fun theDeviceCalendarIsReadOnlyAndWeekStartsFollowSettingsAcrossNewYear() {
        val platform = TestPlatform(Locale.US)
        val family = Occurrence.Source.Device("1", "Family")
        val next = LocalDate(2028, 1, 1)
        platform.deviceEvents = listOf(
            Occurrence(family, "Holiday", "Meet at noon", start, null, start, null),
            Occurrence(family, "Brunch", "", next, 600, next, 660),
        )
        val app = Mewnth(platform)
        app.settings.setShowDeviceCalendars(true)
        val state = CalendarState(app, fixedClock(start))
        state.openDay(start)
        calendar(state) {
            onNode(hasContentDescription("Sunday 26 December")).assertIsDisplayed()
            runOnIdle { app.settings.setWeekStart(DayOfWeek.MONDAY) }
            onNode(hasContentDescription("Sunday 26 December")).assertDoesNotExist()
            onNode(hasContentDescription("Sunday 2 January")).assertIsDisplayed()
            onNode(hasContentDescription("Saturday 1 January, events: 1")).assertIsDisplayed()
            onNode(hasContentDescription("Holiday,", substring = true)).performTouchInput { click() }
            onNode(hasText("Family")).assertIsDisplayed()
            onNode(hasText("Meet at noon")).assertIsDisplayed()
            assertNull(state.sheet)
            onNode(hasText("Close")).performClick()
            runOnIdle { app.settings.setCalendarHidden("1", true) }
            settle()
            onNode(hasContentDescription("Holiday,", substring = true)).assertDoesNotExist()
        }
    }

    @Test
    fun staleRequestsCannotTakeOverTodayOrAWidgetLink() {
        var now = start
        val clock = object : Clock { override fun now() = fixedClock(now).now() }
        val state = CalendarState(Mewnth(TestPlatform()), clock)
        calendar(state) {
            val old = state.nav
            runOnIdle {
                state.openMonth(YearMonth(2032, 8))
                state.goToToday()
                state.finishMonthTurn(old, YearMonth(2028, 1))
            }
            settle()
            state.assertPage(CalendarView.Month, start)
            runOnIdle {
                state.openMonth(YearMonth(2032, 8))
                state.openDayLink("2027-12-30")
                state.back()
                now = LocalDate(2028, 1, 1)
                state.refreshToday()
            }
            settle()
            state.assertPage(CalendarView.Month, LocalDate(2027, 12, 30))
            runOnIdle {
                state.openYear()
                state.sheet = Sheet.Months
                state.openDayLink("not-a-date")
            }
            state.assertPage(CalendarView.Day, now)
            runOnIdle { state.back() }
            state.assertPage(CalendarView.Month, now)
            assertFalse(state.handlesBack)
        }
    }
}
