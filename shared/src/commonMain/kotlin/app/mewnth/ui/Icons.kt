package app.mewnth.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Round-ended pen icons that sit well next to hand lettering. */
object Icons {
    val Sticker = icon("M5 9 A4 4 0 0 1 9 5 H15 A4 4 0 0 1 19 9 V13 L13 19 H9 A4 4 0 0 1 5 15 Z M19 13 H16 A3 3 0 0 0 13 16 V19 M9 10.2 V10.3 M14.5 10.2 V10.3")
    val Themes = icon("M8.5 6.5 H16.5 A2 2 0 0 1 18.5 8.5 V17.5 A2 2 0 0 1 16.5 19.5 H8.5 A2 2 0 0 1 6.5 17.5 V8.5 A2 2 0 0 1 8.5 6.5 Z M9 4 H18.5 A2.5 2.5 0 0 1 21 6.5 V15 M9.5 12.5 H15.5 M9.5 15.8 H13")
    val Settings = icon("M4 8 H11 M17 8 H20 M4 16 H7 M13 16 H20 M14 5.4 A2.6 2.6 0 1 1 13.99 5.4 Z M10 13.4 A2.6 2.6 0 1 1 9.99 13.4 Z")
    val Add = icon("M12 5.5 V18.5 M5.5 12 H18.5", width = 2.6f)
    val Close = icon("M6.5 6.5 L17.5 17.5 M17.5 6.5 L6.5 17.5")
    val Page = icon("M7 5 H17 A2 2 0 0 1 19 7 V18 A2 2 0 0 1 17 20 H7 A2 2 0 0 1 5 18 V7 A2 2 0 0 1 7 5 Z M9 3 V6 M15 3 V6")

    private fun icon(path: String, width: Float = 1.9f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}
