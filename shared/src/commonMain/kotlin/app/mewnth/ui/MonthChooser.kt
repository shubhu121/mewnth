package app.mewnth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mewnth.data.ThemeLibrary
import app.mewnth.model.yearMonth
import app.mewnth.platform.LocaleInfo
import app.mewnth.render.contrast
import app.mewnth.resources.Res
import app.mewnth.resources.a11y_today
import app.mewnth.resources.close
import app.mewnth.theme.ThemePack
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MonthChooser(
    focus: LocalDate,
    today: LocalDate,
    pack: ThemePack,
    themes: ThemeLibrary,
    locale: LocaleInfo,
    showYear: String,
    onMonthClick: (YearMonth) -> Unit,
    onYearClick: () -> Unit,
    onClose: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val columns = when {
            maxWidth >= 480.dp -> 6
            maxWidth >= 270.dp -> 4
            maxWidth >= 200.dp -> 3
            else -> 2
        }
        val rows = 12 / columns
        val illustrated = maxHeight >= 52.dp + 88.dp * rows
        val spacing = if (illustrated) 8.dp else 4.dp
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(spacing)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Row(
                    Modifier.heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClickLabel = showYear, role = Role.Button, onClick = onYearClick)
                        .semantics { heading() }
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val text = if (illustrated) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall
                    Text(locale.number(focus.year), style = text)
                    Icon(Icons.Page, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClose) { Icon(Icons.Close, stringResource(Res.string.close)) }
            }
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    repeat(columns) { column ->
                        val month = YearMonth(focus.year, row * columns + column + 1)
                        MonthOption(
                            month, pack, themes, locale,
                            selected = focus.yearMonth == month,
                            current = today.yearMonth == month,
                            illustrated = illustrated,
                            modifier = Modifier.weight(1f),
                            onClick = { onMonthClick(month) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthOption(
    month: YearMonth,
    pack: ThemePack,
    themes: ThemeLibrary,
    locale: LocaleInfo,
    selected: Boolean,
    current: Boolean,
    illustrated: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val style = pack.style(month)
    val number = month.month.number
    val fill = when {
        selected -> style.todayFill
        illustrated -> Color.Transparent
        else -> colors.surfaceContainerLowest
    }
    val ink = if (selected) style.todayInk else colors.onSurface
    val shape = MaterialTheme.shapes.medium
    val border = if (selected && contrast(fill, colors.surfaceContainerLow) < 3f) Modifier.border(2.dp, colors.onSurface, shape) else Modifier
    val today = if (current) stringResource(Res.string.a11y_today) else null
    Box(
        modifier.heightIn(min = 48.dp)
            .clip(shape)
            .background(fill)
            .then(border)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = locale.monthName(number)
                if (today != null) stateDescription = today
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = if (illustrated) 8.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (illustrated) pack.stickers.getOrNull(number - 1)?.let {
                StickerImage("${pack.id}/$it", themes, Modifier.size(40.dp))
            }
            val text = if (illustrated) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge
            val minimum = with(LocalDensity.current) { 12.dp.toSp().value.coerceAtMost(12f).sp }
            Text(
                locale.shortMonthName(number),
                Modifier.clearAndSetSemantics {},
                color = ink,
                style = text,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = minimum, maxFontSize = text.fontSize),
            )
        }
        if (current) {
            Spacer(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(16.dp, 3.dp)
                    .background(ink, MaterialTheme.shapes.extraSmall),
            )
        }
    }
}
