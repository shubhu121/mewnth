package app.mewnth.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.Mewnth
import app.mewnth.data.PlacedSticker
import app.mewnth.data.ThemeLibrary
import app.mewnth.data.rememberImage
import app.mewnth.model.MonthGrid
import app.mewnth.model.yearMonth
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.MonthScene
import app.mewnth.render.StickerOnDate
import app.mewnth.resources.Res
import app.mewnth.resources.go_to_today
import app.mewnth.resources.new_event
import app.mewnth.resources.settings
import app.mewnth.resources.stickers
import app.mewnth.resources.themes
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

@Composable
fun App(state: CalendarState, onPictureShown: () -> Unit = {}) {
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
    val hand = remember { StickerHand() }

    LaunchedEffect(state) { state.followMidnight() }
    LaunchedEffect(state, state.deck.anchor) { state.followDeviceCalendars(state.deck.month) }

    fun stick(date: LocalDate, image: String) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        scope.launch { app.events.placeSticker(PlacedSticker(date, image, Random.nextInt(-12, 13).toFloat())) }
    }

    val type = rememberTypeCase(app.themes, pack)
    MewnthTheme(pack.style(state.deck.month), type, dark) {
        Box(Modifier.fillMaxSize().background(pack.style(state.deck.month).backdrop)) {
            MonthDeck(
                state = state.deck,
                pack = pack,
                themes = app.themes,
                sceneFor = { month ->
                    val occurrences = remember(month, contents.events, state.deviceMonths) { state.occurrences(month) }
                    rememberScene(month, pack, app.themes, locale, weekStart, state.today, occurrences, contents.stickers)
                },
                onDayClick = { date ->
                    val picked = hand.picked
                    if (picked != null) stick(date, picked) else state.openDay(date)
                },
                modifier = Modifier.fillMaxSize(),
                margins = deskMargins(),
                dim = if (dark) 0.55f else 0f,
                hitTester = hitTester,
                onPictureShown = onPictureShown,
            )
            AnimatedVisibility(
                visible = !state.stickerTrayOpen,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                Dock(
                    today = locale.number(state.today.day),
                    onToday = { scope.launch { state.deck.turnTo(state.today.yearMonth) } },
                    onStickers = { state.stickerTrayOpen = true },
                    onAdd = {
                        val date = state.today.takeIf { it.yearMonth == state.deck.month } ?: state.deck.month.firstDay
                        state.sheet = Sheet.Editor(date)
                    },
                    onThemes = { state.sheet = Sheet.Themes },
                    onSettings = { state.sheet = Sheet.Settings },
                )
            }
            AnimatedVisibility(
                visible = state.stickerTrayOpen,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                StickerTray(
                    themes = app.themes,
                    first = pack,
                    hand = hand,
                    onDrop = { image, point -> hitTester.dayAt(point)?.let { stick(it, image) } },
                    onClose = {
                        hand.picked = null
                        state.stickerTrayOpen = false
                    },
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
): MonthScene {
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val placed = stickers.values.filter { it.date.yearMonth == month }.mapNotNull { sticker ->
        val image by themes.rememberImage(sticker.image, StickerPixels)
        image?.let { sticker.date to StickerOnDate(it, sticker.tilt) }
    }.toMap()
    return remember(month, pack.id, locale, weekStart, today, occurrences, placed, rightToLeft) {
        MonthScene(
            grid = MonthGrid(month, weekStart),
            layout = pack.layout,
            style = pack.style(month),
            locale = locale,
            today = today.takeIf { it.yearMonth == month },
            rightToLeft = rightToLeft,
            marks = occurrences.countsIn(month),
            notes = occurrences.filter { it.startDate.yearMonth == month },
            stickers = placed,
        )
    }
}

/** Room for the status bar above the page and the dock below it. */
@Composable
private fun deskMargins(): PaddingValues {
    val bars = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal).asPaddingValues()
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = bars.calculateStartPadding(direction),
        top = bars.calculateTopPadding(),
        end = bars.calculateEndPadding(direction),
        bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 76.dp,
    )
}

const val StickerPixels = 320

@Composable
private fun Dock(
    today: String,
    onToday: () -> Unit,
    onStickers: () -> Unit,
    onAdd: () -> Unit,
    onThemes: () -> Unit,
    onSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.navigationBarsPadding()
            .padding(bottom = 12.dp)
            .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
            .background(colors.surfaceContainerLowest, CircleShape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockButton(Icons.Page, stringResource(Res.string.go_to_today), onToday) {
            Text(today, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.labelSmall, color = colors.onSurface)
        }
        DockButton(Icons.Sticker, stringResource(Res.string.stickers), onStickers)
        DockButton(Icons.Add, stringResource(Res.string.new_event), onAdd, colors.primary, colors.onPrimary)
        DockButton(Icons.Themes, stringResource(Res.string.themes), onThemes)
        DockButton(Icons.Settings, stringResource(Res.string.settings), onSettings)
    }
}

@Composable
private fun DockButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    fill: Color = Color.Transparent,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    inside: @Composable () -> Unit = {},
) {
    Box(
        Modifier.size(50.dp)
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
