package app.mewnth.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.mewnth.Mewnth
import app.mewnth.data.PlacedSticker
import app.mewnth.data.ThemeLibrary
import app.mewnth.data.rememberImage
import app.mewnth.model.MonthGrid
import app.mewnth.model.index
import app.mewnth.model.monthFromIndex
import app.mewnth.model.yearMonth
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.MonthScene
import app.mewnth.render.PageRoom
import app.mewnth.render.StickerOnDate
import app.mewnth.render.layoutFor
import app.mewnth.render.suitsDarkIcons
import app.mewnth.resources.Res
import app.mewnth.resources.go_to_today
import app.mewnth.resources.new_event
import app.mewnth.resources.settings
import app.mewnth.resources.stickers
import app.mewnth.resources.themes
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.MonthStyle
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun App(
    state: CalendarState,
    onPictureShown: () -> Unit = {},
    onSystemBars: (SystemBars) -> Unit = {},
) {
    val app = state.app
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val settings by app.settings.state.collectAsState()
    val contents by app.events.contents.collectAsState()
    val pack = remember(settings.themeId) { app.themes.pack(settings.themeId) }
    val locale = remember { app.platform.locale() }
    val weekStart = settings.weekStart ?: locale.firstDayOfWeek
    val dark = isSystemInDarkTheme()
    val hitTester = remember { DayHitTester() }
    val hand = state.hand
    var pictureShown by remember(state) { mutableStateOf(false) }
    val reportPicture = {
        if (!pictureShown) {
            pictureShown = true
            onPictureShown()
        }
    }
    val nav = state.nav
    val month = nav.focus.yearMonth
    val inMonth = nav.view == CalendarView.Month

    LaunchedEffect(state) { state.followMidnight() }
    LaunchedEffect(state, month, settings.showDeviceCalendars, settings.hiddenCalendars) {
        state.followDeviceCalendars(month)
    }

    fun stick(date: LocalDate, image: String) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        scope.launch { app.events.placeSticker(PlacedSticker(date, image, Random.nextInt(-12, 13).toFloat())) }
    }

    val onDate = { date: LocalDate ->
        val picked = hand.picked
        if (picked != null) stick(date, picked) else state.selectDay(date)
    }
    val type = rememberTypeCase(app.themes, pack)
    val facing by remember(state) {
        derivedStateOf {
            if (state.nav.view == CalendarView.Month) state.deck.monthAt(state.deck.position.value.roundToInt())
            else state.nav.focus.yearMonth
        }
    }
    val page = pack.style(facing)
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val sideBySide = inMonth && PageRoom.splits(window.toSize(), with(density) { LeastToolbarWidth.toPx() })
    val paper = if (nav.view == CalendarView.Year && pack.layout == LayoutKind.Stand) page.backdrop else page.paper
    val bars = SystemBars(
        lightAtTop = if (inMonth) layoutFor(pack.layout).isLightAtTop(page, app.themes.artFacts(pack, facing), sideBySide)
        else suitsDarkIcons(paper),
        // The sticker tray covers the foot of the page, and follows the phone's dark theme. Beside the art it covers only
        // half of it, and stops short of the navigation buttons.
        lightAtBottom = if (state.stickerTrayOpen && !sideBySide) !dark else suitsDarkIcons(paper),
    )
    LaunchedEffect(bars) { onSystemBars(bars) }
    val foot = Modifier.fillMaxWidth(if (sideBySide) 0.5f else 1f)
    var trayHeight by remember { mutableStateOf(0.dp) }
    val belowPage by animateDpAsState(
        if (state.stickerTrayOpen) trayHeight else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ToolbarHeight,
    )
    MewnthTheme(pack.style(month), type, dark) {
        Box(Modifier.fillMaxSize().background(pack.style(month).backdrop)) {
            val margins = pageMargins(belowPage)
            when (nav.view) {
                CalendarView.Month -> MonthDeck(
                    state = state.deck,
                    pack = pack,
                    themes = app.themes,
                    sceneFor = { shown ->
                        val occurrences = remember(shown, contents.events, state.deviceMonths) { state.occurrences(shown) }
                        rememberScene(
                            shown, pack, app.themes, locale, weekStart, state.today, occurrences, contents.stickers,
                            focus = nav.focus.takeIf { shown == month },
                        )
                    },
                    onDayClick = onDate,
                    onMonthClick = {
                        state.closeStickerTray()
                        state.sheet = Sheet.Months
                    },
                    onYearClick = state::openYear,
                    onMonthTurn = { state.finishMonthTurn(nav, it) },
                    modifier = Modifier.fillMaxSize(),
                    margins = margins,
                    hitTester = hitTester,
                    onPictureShown = reportPicture,
                )
                CalendarView.Day -> key(state.recenter) {
                    val occurrences = remember(month, contents.events, state.deviceMonths) { state.occurrences(month) }
                    val scene = rememberScene(month, pack, app.themes, locale, weekStart, state.today, occurrences, contents.stickers)
                    val week = remember(scene, nav.focus, contents.events, state.deviceMonths) {
                        val first = nav.focus.day - scene.grid.column(nav.focus.day)
                        val neighbor = when {
                            first < 1 -> monthFromIndex(month.index - 1)
                            first + 6 > scene.grid.dayCount -> monthFromIndex(month.index + 1)
                            else -> return@remember scene
                        }
                        scene.copy(marks = scene.marks + state.occurrences(neighbor).countsIn(neighbor))
                    }
                    DayView(
                        date = nav.focus,
                        scene = week,
                        pack = pack,
                        themes = app.themes,
                        occurrences = occurrences,
                        onDayClick = onDate,
                        onStep = state::shiftPeriod,
                        onBack = state::back,
                        onMonth = { state.openMonth() },
                        onYear = state::openYear,
                        onEdit = { state.sheet = Sheet.Editor(nav.focus, it) },
                        onAddAt = { day, minute -> state.sheet = Sheet.Editor(day, initialMinute = minute) },
                        onStickers = state::openStickerTray,
                        clock = state.clock,
                        margins = margins,
                        onPictureShown = reportPicture,
                    )
                }
                CalendarView.Year -> key(state.recenter) {
                    YearView(
                        focus = nav.focus,
                        today = state.today,
                        pack = pack,
                        themes = app.themes,
                        locale = locale,
                        weekStart = weekStart,
                        onMonthClick = state::openMonth,
                        onYearStep = state::shiftPeriod,
                        margins = margins,
                    )
                }
            }
            AnimatedVisibility(
                visible = !state.stickerTrayOpen,
                modifier = Modifier.align(AbsoluteAlignment.BottomRight).then(foot),
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                Toolbar(
                    page = page,
                    today = locale.number(state.today.day),
                    onToday = state::goToToday,
                    onStickers = state::openStickerTray,
                    onAdd = { state.sheet = Sheet.Editor(state.nav.focus) },
                    onThemes = { state.sheet = Sheet.Themes },
                    onSettings = { state.sheet = Sheet.Settings },
                )
            }
            AnimatedVisibility(
                visible = state.stickerTrayOpen,
                modifier = Modifier.align(AbsoluteAlignment.BottomRight).then(foot),
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                StickerTray(
                    modifier = Modifier.onSizeChanged { trayHeight = with(density) { it.height.toDp() } }
                        .then(if (sideBySide) Modifier.windowInsetsPadding(WindowInsets.tappableElement.only(WindowInsetsSides.Right + WindowInsetsSides.Bottom)) else Modifier),
                    themes = app.themes,
                    first = pack,
                    hand = hand,
                    onDrop = { image, point -> if (state.stickerTrayOpen) hitTester.dayAt(point)?.let { stick(it, image) } },
                    onClose = state::closeStickerTray,
                )
            }
            StickerInHand(hand, app.themes)
        }
        Sheets(state, pack, locale)
    }
}

@Composable
fun rememberScene(
    month: YearMonth,
    pack: ThemePack,
    themes: ThemeLibrary,
    locale: LocaleInfo,
    weekStart: DayOfWeek,
    today: LocalDate,
    occurrences: List<app.mewnth.model.Occurrence>,
    stickers: Map<LocalDate, PlacedSticker>,
    focus: LocalDate? = null,
): MonthScene {
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val placed = stickers.values.filter { it.date.yearMonth == month }.mapNotNull { sticker ->
        val image by themes.rememberImage(sticker.image, StickerPixels)
        image?.let { sticker.date to StickerOnDate(it, sticker.tilt) }
    }.toMap()
    return remember(month, pack.id, locale, weekStart, today, occurrences, placed, rightToLeft, focus) {
        MonthScene(
            grid = MonthGrid(month, weekStart),
            layout = pack.layout,
            style = pack.style(month),
            locale = locale,
            today = today.takeIf { it.yearMonth == month },
            rightToLeft = rightToLeft,
            marks = occurrences.countsIn(month),
            art = themes.artFacts(pack, month),
            stickers = placed,
            focus = focus,
        )
    }
}

/** Keeps the lettering and the dates clear of the system bars, and of whatever stands at the foot of the page. */
@Composable
private fun pageMargins(bottom: Dp): PaddingValues {
    val bars = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).asPaddingValues()
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = bars.calculateStartPadding(direction),
        top = bars.calculateTopPadding(),
        end = bars.calculateEndPadding(direction),
        bottom = bottom,
    )
}

/** Whether the page is light behind each system bar, so its icons can be dark there. */
data class SystemBars(val lightAtTop: Boolean, val lightAtBottom: Boolean)

private val ToolbarHeight = 60.dp

/** Five full-size buttons and the margins beside them. */
val LeastToolbarWidth = 290.dp

const val StickerPixels = 320

/** Printed on the foot of the page, in the page's own ink. */
@Composable
private fun Toolbar(
    page: MonthStyle,
    today: String,
    onToday: () -> Unit,
    onStickers: () -> Unit,
    onAdd: () -> Unit,
    onThemes: () -> Unit,
    onSettings: () -> Unit,
) {
    val ink by animateColorAsState(page.ink)
    val fill by animateColorAsState(page.todayFill)
    val onFill by animateColorAsState(page.todayInk)
    Row(
        Modifier.navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .wrapContentWidth()
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .height(ToolbarHeight)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Each may use a fifth of the width, so in a very narrow window they shrink and none is pushed out.
        val fifth = Modifier.weight(1f, fill = false)
        ToolbarButton(Icons.Page, stringResource(Res.string.go_to_today), onToday, ink, fifth) {
            // Part of the icon, so it keeps the icon's size when the phone's text is larger.
            val size = with(LocalDensity.current) { 11.dp.toSp() }
            Text(today, Modifier.padding(top = 3.dp), color = ink, style = MaterialTheme.typography.labelSmall.copy(fontSize = size, lineHeight = size))
        }
        ToolbarButton(Icons.Sticker, stringResource(Res.string.stickers), onStickers, ink, fifth)
        ToolbarButton(Icons.Add, stringResource(Res.string.new_event), onAdd, onFill, fifth, fill)
        ToolbarButton(Icons.Themes, stringResource(Res.string.themes), onThemes, ink, fifth)
        ToolbarButton(Icons.Settings, stringResource(Res.string.settings), onSettings, ink, fifth)
    }
}

@Composable
private fun ToolbarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier,
    fill: Color = Color.Transparent,
    inside: @Composable () -> Unit = {},
) {
    Box(
        modifier.size(50.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(27.dp), tint)
        inside()
    }
}
