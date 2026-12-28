package app.mewnth.render

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import app.mewnth.theme.LayoutKind

/** Where one page sits inside the desk, in pixels. The page draws in its own coordinates. */
@Immutable
data class PageGeometry(
    val page: Rect,
    val art: Rect,
    val grid: GridMetrics,
    /** The part of the page that is paper, for its shadow and its edges. */
    val paper: Rect,
) {
    fun movedBy(offset: Offset): PageGeometry = copy(page = page.translate(offset))
}

/** One way of printing a month. Every measure is a share of the page width, so previews and widgets scale. */
interface MonthLayout {
    fun geometry(desk: Size, rows: Int, monthNumber: Int, rightToLeft: Boolean): PageGeometry

    fun paperShape(geometry: PageGeometry): Shape

    fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase)

    fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap)

    /** Lettering that sits on top of the art. */
    fun DrawScope.paintOverArt(scene: MonthScene, geometry: PageGeometry, type: TypeCase) = Unit

    /** What stands on the desk and stays put while pages move: an easel, a ring, a glued edge. */
    fun DrawScope.paintBehind(accent: Color, geometry: PageGeometry) = Unit

    fun DrawScope.paintInFront(accent: Color, geometry: PageGeometry) = Unit
}

fun layoutFor(kind: LayoutKind): MonthLayout = when (kind) {
    LayoutKind.Card -> CardLayout
    LayoutKind.Postcard -> PostcardLayout
    LayoutKind.Stand -> StandLayout
    LayoutKind.Split -> SplitLayout
    LayoutKind.Strip -> StripLayout
}

/** Centres a page of [width] by [height] units in the desk, as large as fits with a margin. */
internal fun fitPage(desk: Size, width: Float, height: Float, margin: Float = 0.05f, maxWidth: Float = 1f): Rect {
    val pad = minOf(desk.width, desk.height) * margin
    val unit = minOf((desk.width * maxWidth - pad * 2) / width, (desk.height - pad * 2) / height)
    val size = Size(width * unit, height * unit)
    return Rect(Offset((desk.width - size.width) / 2, (desk.height - size.height) / 2), size)
}
