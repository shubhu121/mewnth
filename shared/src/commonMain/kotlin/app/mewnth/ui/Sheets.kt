package app.mewnth.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mewnth.platform.LocaleInfo
import app.mewnth.resources.Res
import app.mewnth.resources.show_year
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheets(state: CalendarState, pack: ThemePack, locale: LocaleInfo) {
    val sheet = state.sheet ?: return
    key(sheet::class) {
        val scope = rememberCoroutineScope()
        val sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
        val close: () -> Unit = {
            scope.launch { sheetState.hide() }.invokeOnCompletion { if (state.sheet == sheet) state.sheet = null }
        }
        ModalBottomSheet(onDismissRequest = { if (state.sheet == sheet) state.sheet = null }, sheetState = sheetState) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
                when (sheet) {
                    is Sheet.Stickers -> DateStickers(state, pack, locale, sheet.date)
                    Sheet.Months -> MonthChooser(
                        focus = state.nav.focus,
                        today = state.today,
                        pack = pack,
                        themes = state.app.themes,
                        locale = locale,
                        showYear = stringResource(Res.string.show_year),
                        onMonthClick = { close(); state.openMonth(it) },
                        onYearClick = { close(); state.openYear() },
                        onClose = close,
                    )
                    is Sheet.Editor -> EventEditor(state, locale, sheet, close)
                    Sheet.Themes -> ThemePicker(state, locale, close)
                    Sheet.Settings -> SettingsSheet(state, locale)
                }
            }
        }
    }
}
