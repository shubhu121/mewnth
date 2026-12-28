package app.mewnth.render

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import app.mewnth.theme.ArtFacts
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.MonthStyle

/**
 * The window a page fills, and the part of it that is clear of the system bars and the toolbar. A page that is
 * [sideBySide] has its art on the left, and its dates on the right with the toolbar below them.
 */
@Immutable
data class PageRoom(
    val page: Size,
    val clear: Rect,
    val sideBySide: Boolean,
    /** Navigation buttons on the left and at the foot of the window. A gesture handle needs no room. */
    val buttonsLeft: Float = 0f,
    val buttonsBottom: Float = 0f,
) {
    companion object {
        /** Wide windows are split, as long as half of one is at least [leastHalf] wide. */
        fun splits(page: Size, leastHalf: Float = 0f): Boolean =
            page.height < page.width * 1.1f && page.width / 2 >= leastHalf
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
    fun isLightAtTop(style: MonthStyle, art: ArtFacts, sideBySide: Boolean): Boolean = suitsDarkIcons(style.paper)
}

fun layoutFor(kind: LayoutKind): MonthLayout = when (kind) {
    LayoutKind.Card -> CardLayout
    LayoutKind.Postcard -> PostcardLayout
    LayoutKind.Stand -> StandLayout
    LayoutKind.Split -> SplitLayout
    LayoutKind.Strip -> StripLayout
}
