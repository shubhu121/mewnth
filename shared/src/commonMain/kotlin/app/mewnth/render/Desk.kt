package app.mewnth.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import app.mewnth.theme.LayoutKind

/** The surface each kind of calendar lies on. */
fun DrawScope.paintDesk(layout: LayoutKind, color: Color, geometry: PageGeometry) {
    drawRect(color)
    when (layout) {
        LayoutKind.Card, LayoutKind.Strip -> windowLight()
        LayoutKind.Postcard -> gingham(color)
        LayoutKind.Stand -> shelf(color, StandLayout.floor(geometry))
        LayoutKind.Split -> cuttingMat(color)
    }
}

private fun DrawScope.windowLight() = drawRect(
    Brush.linearGradient(
        0f to Color.Black.copy(alpha = 0.10f),
        0.30f to Color.Black.copy(alpha = 0.03f),
        0.36f to Color.White.copy(alpha = 0.26f),
        0.72f to Color.White.copy(alpha = 0.10f),
        0.80f to Color.Black.copy(alpha = 0.05f),
        1f to Color.Black.copy(alpha = 0.12f),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    ),
)

private fun DrawScope.gingham(color: Color) {
    val check = size.width / 11
    val thread = lerp(color, Color.White, 0.62f).copy(alpha = 0.55f)
    var x = check * 0.5f
    while (x < size.width) {
        drawRect(thread, Offset(x, 0f), Size(check, size.height))
        x += check * 2
    }
    var y = check * 0.5f
    while (y < size.height) {
        drawRect(thread, Offset(0f, y), Size(size.width, check))
        y += check * 2
    }
}

private fun DrawScope.shelf(color: Color, floor: Float) {
    val back = floor - size.width * 0.055f
    drawRect(lerp(color, Color(0xFF8A4B2A), 0.42f), Offset(0f, back), Size(size.width, size.height - back))
    drawRect(lerp(color, Color.White, 0.25f).copy(alpha = 0.5f), Offset(0f, back), Size(size.width, size.width * 0.006f))
    val edge = floor + size.width * 0.075f
    drawRect(lerp(color, Color(0xFF5E2F1A), 0.58f), Offset(0f, edge), Size(size.width, size.height - edge))
}

private fun DrawScope.cuttingMat(color: Color) {
    val step = size.width / 16
    val line = Color.White.copy(alpha = 0.22f)
    var index = 0
    var x = step / 2
    while (x < size.width) {
        drawRect(line, Offset(x, 0f), Size(if (index % 4 == 0) size.width * 0.005f else size.width * 0.002f, size.height))
        x += step
        index++
    }
    index = 0
    var y = step / 2
    while (y < size.height) {
        drawRect(line, Offset(0f, y), Size(size.width, if (index % 4 == 0) size.width * 0.005f else size.width * 0.002f))
        y += step
        index++
    }
}
