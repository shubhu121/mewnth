package app.mewnth.render

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import app.mewnth.theme.ArtFacts
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.MonthStyle

/** The window a page fills, and the part of it that is clear of the system bars and the toolbar. */
@Immutable
data class PageRoom(val page: Size, val clear: Rect) {
    /** Wide windows put the art on one side, and the dates with the toolbar on the other. */
    val isSideBySide: Boolean get() = isSideBySide(page)

    companion object {
        fun isSideBySide(page: Size): Boolean = page.height < page.width * 1.1f
    }
}

/** Where everything on one page goes, in pixels from the page's top left corner. */
@Immutable
data class PageGeometry(
    val page: Size,
    val art: Rect,
    val title: Rect,
    val grid: GridMetrics,
    /** The part of the page that is paper. A stand's cats rise above it, in front of the wall. */
    val paper: Rect,
    /** Height of the system bar that the page shows through. */
    val topBar: Float,
)

/** One way of printing a month. A page fills whatever room it is given. */
interface MonthLayout {
    fun geometry(room: PageRoom, rows: Int, monthNumber: Int, rightToLeft: Boolean, art: ArtFacts): PageGeometry

    fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase)

    fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap)

    /** Drawn on top of the art. */
    fun DrawScope.paintOverArt(scene: MonthScene, geometry: PageGeometry) = Unit

    /** Whether the page is light where the status bar sits on it. */
    fun isLightAtTop(style: MonthStyle, art: ArtFacts): Boolean = style.paper.luminance() > 0.35f
}

fun layoutFor(kind: LayoutKind): MonthLayout = when (kind) {
    LayoutKind.Card -> CardLayout
    LayoutKind.Postcard -> PostcardLayout
    LayoutKind.Stand -> StandLayout
    LayoutKind.Split -> SplitLayout
    LayoutKind.Strip -> StripLayout
}
