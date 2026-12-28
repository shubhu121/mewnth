package app.mewnth.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mewnth.data.PlacedSticker
import app.mewnth.platform.LocaleInfo
import app.mewnth.resources.Res
import app.mewnth.resources.remove_sticker
import app.mewnth.resources.stickers
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

@Composable
internal fun DateStickers(state: CalendarState, pack: ThemePack, locale: LocaleInfo, date: LocalDate) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val contents by state.app.events.contents.collectAsState()
    val sticker = contents.stickers[date]
    val colors = MaterialTheme.colorScheme

    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(locale.number(date.day), style = MaterialTheme.typography.displayLarge, color = colors.primary)
                Text(locale.longDate(date), style = MaterialTheme.typography.titleMedium)
            }
            if (sticker != null) StickerImage(sticker.image, state.app.themes, Modifier.size(96.dp))
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.stickers), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (sticker != null) {
                TextButton({ scope.launch { state.app.events.removeSticker(date) } }) {
                    Text(stringResource(Res.string.remove_sticker))
                }
            }
        }
        val stickers = remember(pack.id) { state.app.themes.stickers(pack) }
        LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(stickers, key = { it }) { image ->
                val chosen = sticker?.image == image
                StickerImage(
                    image,
                    state.app.themes,
                    Modifier.size(66.dp)
                        .clip(MaterialTheme.shapes.small)
                        .border(2.dp, if (chosen) colors.primary else Color.Transparent, MaterialTheme.shapes.small)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            scope.launch {
                                state.app.events.placeSticker(PlacedSticker(date, image, Random.nextInt(-12, 13).toFloat()))
                            }
                        }
                        .semantics { contentDescription = stickerName(image) }
                        .padding(4.dp),
                )
            }
        }
    }
}
