package app.mewnth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.mewnth.Mewnth
import app.mewnth.model.yearMonth
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** Picks the theme of a single widget. Null means it follows the app. */
@Composable
fun WidgetThemeScreen(app: Mewnth, title: String, followLabel: String, current: String?, onPick: (String?) -> Unit) {
    val today = remember { Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()) }
    val locale = remember { app.platform.locale() }
    val appPack = remember { app.themes.pack(app.settings.state.value.themeId) }
    MewnthTheme(appPack.style(today.yearMonth), rememberTypeCase(app.themes, appPack), isSystemInDarkTheme()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding(),
            contentPadding = PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                    val size = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    if (current == null) {
                        Button({ onPick(null) }, size) { Text(followLabel) }
                    } else {
                        OutlinedButton({ onPick(null) }, size) { Text(followLabel) }
                    }
                }
            }
            items(app.themes.ids) { id ->
                val pack = remember(id) { app.themes.pack(id) }
                val scene = rememberScene(today.yearMonth, pack, app.themes, locale, app.weekStart, today, emptyList(), emptyMap())
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemePreview(
                        pack, scene, app.themes,
                        Modifier.fillMaxWidth().aspectRatio(0.6f)
                            .clip(MaterialTheme.shapes.large)
                            .border(3.dp, if (current == id) MaterialTheme.colorScheme.primary else Color.Transparent, MaterialTheme.shapes.large)
                            .clickable { onPick(id) },
                    )
                    Text(pack.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
