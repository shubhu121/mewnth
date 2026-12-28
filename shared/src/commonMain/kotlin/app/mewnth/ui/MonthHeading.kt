package app.mewnth.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.mewnth.render.MonthScene
import app.mewnth.render.PageGeometry
import app.mewnth.render.TypeCase

@Composable
internal fun rememberMonthHeading(
    scene: MonthScene,
    geometry: PageGeometry,
    type: TypeCase,
    onMonthClick: () -> Unit,
    onYearClick: () -> Unit,
): MonthHeading {
    val minimum = with(LocalDensity.current) { LocalViewConfiguration.current.minimumTouchTargetSize.toSize() }
    return remember(scene, geometry.title, type, minimum, onMonthClick, onYearClick) {
        val bounds = measureMonthHeading(scene, geometry.title, type, minimum)
        MonthHeading(scene, bounds, onMonthClick, onYearClick)
    }
}

internal class MonthHeading(
    private val scene: MonthScene,
    private val bounds: MonthHeadingBounds,
    private val onMonthClick: () -> Unit,
    private val onYearClick: () -> Unit,
) {
    fun tap(point: Offset): Boolean {
        when {
            point in bounds.year -> onYearClick()
            point in bounds.month || bounds.number?.contains(point) == true -> onMonthClick()
            else -> return false
        }
        return true
    }

    @Composable
    fun Semantics(chooseMonth: String, showYear: String) {
        Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
            bounds.number?.let { Target(it, scene.locale.number(scene.monthNumber, 2), chooseMonth, onMonthClick) }
            Target(bounds.month, scene.monthName, chooseMonth, onMonthClick)
            Target(bounds.year, scene.year, showYear, onYearClick)
        }
    }

    @Composable
    private fun Target(area: Rect, label: String, action: String, activate: () -> Unit) {
        if (area.isEmpty) return
        Spacer(
            Modifier.placePx(area).semantics {
                heading()
                role = Role.Button
                contentDescription = label
                onClick(action) {
                    activate()
                    true
                }
            },
        )
    }
}
