package app.mewnth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.mewnth.data.ThemeLibrary
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.MonthScene
import app.mewnth.render.layoutFor
import app.mewnth.render.paintDesk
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

    // The preview takes the height that is left, so the button below it can be reached on a short screen.
    Column {
        Text(
            stringResource(Res.string.themes),
            Modifier.padding(horizontal = 24.dp),
            style = MaterialTheme.typography.headlineSmall,
        )
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 480.dp).padding(top = 12.dp),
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
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            repeat(themes.ids.size) { index ->
                val colors = MaterialTheme.colorScheme
                Box(Modifier.size(7.dp).background(if (index == pager.currentPage) colors.primary else colors.outlineVariant, CircleShape))
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(shown.name, style = MaterialTheme.typography.titleLarge)
            Text(
                shown.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        val inUse = shown.id == settings.themeId
        Button(
            onClick = {
                state.app.settings.setTheme(shown.id)
                onClose()
            },
            enabled = !inUse,
            modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth().heightIn(min = 50.dp),
        ) {
            Text(if (inUse) stringResource(Res.string.theme_in_use) else stringResource(Res.string.theme_use, shown.name))
        }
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
        val geometry = remember(layout, desk, scene.grid.rows, scene.monthNumber) {
            layout.geometry(desk, scene.grid.rows, scene.monthNumber, rightToLeft)
        }
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                paintDesk(pack.layout, scene.style.backdrop, geometry)
                with(layout) { paintBehind(scene.style.accent, geometry) }
            },
        )
        Box(Modifier.placePx(geometry.page)) {
            PaperShadow(geometry, layout)
            PageFace(scene, geometry, layout, type, pack, themes)
        }
        Spacer(Modifier.fillMaxSize().drawBehind { with(layout) { paintInFront(scene.style.accent, geometry) } })
    }
}
