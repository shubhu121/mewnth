package app.mewnth.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.random.Random

/** The bitten edge above a sheet that was torn along a perforation. Hidden under the pad's binding until then. */
fun DrawScope.paintTornFibres(width: Float) {
    val teeth = 44
    val step = width / teeth
    val depth = width * 0.012f
    val edge = Path().apply {
        moveTo(0f, 1f)
        for (i in 0 until teeth) {
            lineTo((i + 0.35f) * step, if (i % 3 == 0) -depth else -depth * 0.7f)
            lineTo((i + 0.65f) * step, -depth * 0.8f)
            lineTo((i + 1) * step, 0f)
        }
        lineTo(width, 1f)
        close()
    }
    drawPath(edge, Color(0xFFFFFBF2))
}

private val grainBrush: ShaderBrush by lazy {
    val side = 160
    val tile = ImageBitmap(side, side)
    val canvas = Canvas(tile)
    val random = Random(27)
    val paint = Paint()
    repeat(1500) {
        val light = it % 3 != 0
        paint.color = if (light) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.10f)
        val x = random.nextFloat() * side
        val y = random.nextFloat() * side
        val length = 1f + random.nextFloat() * 1.4f
        canvas.drawRect(Rect(Offset(x, y), Size(length, length)), paint)
    }
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}

/** Speckle left by a drum printer. */
fun DrawScope.paintGrain(size: Size) = drawRect(grainBrush, size = size)
