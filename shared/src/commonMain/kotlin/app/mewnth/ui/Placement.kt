package app.mewnth.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/** Pages are measured in pixels by the painters, so the views over them are placed in pixels too. */
fun Modifier.sizePx(size: Size): Modifier = layout { measurable, _ ->
    val width = size.width.roundToInt()
    val height = size.height.roundToInt()
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { placeable.place(0, 0) }
}

fun Modifier.placePx(rect: Rect): Modifier = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints.fixed(rect.width.roundToInt(), rect.height.roundToInt()))
    layout(placeable.width, placeable.height) { placeable.place(rect.left.roundToInt(), rect.top.roundToInt()) }
}
