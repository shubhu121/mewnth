package app.mewnth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.data.ThemeLibrary
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.MonthScene
import app.mewnth.render.PageRoom
import app.mewnth.render.layoutFor
import app.mewnth.resources.Res
import app.mewnth.resources.theme_in_use
import app.mewnth.resources.theme_use
import app.mewnth.resources.themes
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun ThemePicker(state: CalendarState, locale: LocaleInfo, onClose: () -> Unit) {
    val themes = state.app.themes
    val settings by state.app.settings.state.collectAsState()
    val contents by state.app.events.contents.collectAsState()
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(themes.ids.indexOf(settings.themeId).coerceAtLeast(0)) { themes.ids.size }
    val month = state.deck.month
    val shown = themes.pack(themes.ids[pager.currentPage])

    val short = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 560.dp

    Column {
        if (!short) {
            Text(
                stringResource(Res.string.themes),
                Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        // The preview takes the height that is left, so the button below it can always be reached.
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 480.dp),
            contentPadding = PaddingValues(horizontal = 58.dp),
            pageSpacing = 14.dp,
        ) { index ->
            val pack = remember(index) { themes.pack(themes.ids[index]) }
            val occurrences = remember(month, contents.events, state.deviceMonths) { state.occurrences(month) }
            val scene = rememberScene(
                month, pack, themes, locale, settings.weekStart ?: locale.firstDayOfWeek, state.today, occurrences, contents.stickers,
            )
            ThemePreview(
                pack, scene, themes,
                Modifier.fillMaxSize()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .clickable { scope.launch { pager.animateScrollToPage(index) } }
                    .semantics { contentDescription = pack.name },
            )
        }
        if (!short) PageDots(themes.ids.size, pager.currentPage)
        val use = @Composable { modifier: Modifier ->
            val inUse = shown.id == settings.themeId
            Button(
                onClick = {
                    state.app.settings.setTheme(shown.id)
                    onClose()
                },
                enabled = !inUse,
                modifier = modifier.heightIn(min = 50.dp),
            ) {
                Text(if (inUse) stringResource(Res.string.theme_in_use) else stringResource(Res.string.theme_use, shown.name))
            }
        }
        if (short) {
            Row(
                Modifier.padding(start = 58.dp, end = 58.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThemeName(shown, TextAlign.Start, Modifier.weight(1f))
                use(Modifier)
            }
        } else {
            ThemeName(shown, TextAlign.Center, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp))
            use(Modifier.padding(horizontal = 24.dp).fillMaxWidth())
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { Box(Modifier.size(7.dp).background(if (it == current) colors.primary else colors.outlineVariant, CircleShape)) }
    }
}

@Composable
private fun ThemeName(pack: ThemePack, align: TextAlign, modifier: Modifier) {
    Column(modifier) {
        Text(pack.name, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = align)
        Text(
            pack.tagline,
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
        )
    }
}

/** The real page at a smaller size, drawn by the same painters as the calendar itself. */
@Composable
fun ThemePreview(pack: ThemePack, scene: MonthScene, themes: ThemeLibrary, modifier: Modifier = Modifier) {
    val layout = layoutFor(pack.layout)
    val type = rememberTypeCase(themes, pack)
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(modifier) {
        val desk = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val geometry = remember(layout, desk, scene.grid.rows, scene.monthNumber, scene.art) {
            val edge = desk.width * 0.035f
            val clear = Rect(0f, edge, desk.width, desk.height - edge)
            layout.geometry(PageRoom(desk, clear, PageRoom.splits(desk)), scene.grid.rows, scene.monthNumber, rightToLeft, scene.art)
        }
        Box(Modifier.fillMaxSize().background(scene.style.backdrop)) {
            PageFace(scene, geometry, layout, type, pack, themes)
        }
    }
}
