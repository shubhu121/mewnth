package app.mewnth.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import app.mewnth.theme.ArtFacts
import app.mewnth.theme.MonthStyle

private const val WideArt = 16f / 9f

/** Faces are in the upper half of the paintings, so a shallow crop keeps more of the top. */
private const val HighBias = 0.3f

private fun MonthScene.start(box: Rect): Float = if (rightToLeft) box.right else box.left

private fun MonthScene.end(box: Rect): Float = if (rightToLeft) box.left else box.right

private val MonthScene.atStart: Anchor get() = if (rightToLeft) Anchor.End else Anchor.Start

private val MonthScene.atEnd: Anchor get() = if (rightToLeft) Anchor.Start else Anchor.End

/** A saturated card with a loose drawing over hand-lettered dates, and another drawing on its back. */
object CardLayout : MonthLayout {
    override fun geometry(room: PageRoom, rows: Int, monthNumber: Int, rightToLeft: Boolean, art: ArtFacts): PageGeometry {
        val bands = arrange(room, ArtRoom(least = 30f, ideal = 62f, most = 74f), titleHeight = 20f, rows)
        return PageGeometry(
            page = room.page,
            art = placeDrawing(art, bands.art, WideArt),
            title = bands.title,
            grid = bands.grid(rows, digit = 7.4f, weekday = 5.4f, rightToLeft),
            paper = Rect(Offset.Zero, room.page),
            topBar = room.clear.top,
        )
    }

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        drawRect(scene.style.paper)
        val box = geometry.title
        val size = minOf(box.height * 0.74f, box.width * 0.17f)
        val baseline = box.center.y + size * 0.36f
        val inset = box.width * 0.025f
        val year = type.layout(scene.year, type.grid, size * 0.5f)
        val name = type.fit(scene.monthName, type.titleOf(scene), size, box.width - year.size.width - inset * 4)
        val side = if (scene.rightToLeft) -inset else inset
        letter(name, scene.start(box) + side, baseline, scene.style.accent, scene.atStart)
        letter(year, scene.end(box) - side, baseline, scene.style.ink, scene.atEnd)
        paintGrid(scene, geometry.grid, type)
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageFit(art, geometry.art)
}

/** A painting that runs off the top of the page, over cream paper with a big month number. */
object PostcardLayout : MonthLayout {
    override fun geometry(room: PageRoom, rows: Int, monthNumber: Int, rightToLeft: Boolean, art: ArtFacts): PageGeometry {
        val bands = arrange(room, ArtRoom(least = 34f, ideal = 80f, most = 82f, bleeds = true), titleHeight = 22f, rows)
        return PageGeometry(
            page = room.page,
            art = bands.art,
            title = bands.title,
            grid = bands.grid(rows, digit = 5.8f, weekday = 4.4f, rightToLeft),
            paper = Rect(Offset.Zero, room.page),
            topBar = room.clear.top,
        )
    }

    override fun isLightAtTop(style: MonthStyle, art: ArtFacts, sideBySide: Boolean): Boolean =
        if (sideBySide) suitsDarkIcons(style.paper) else art.topLight > 0.55f

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        drawRect(scene.style.paper)
        val box = geometry.title
        val size = minOf(box.height * 0.86f, box.width * 0.21f)
        val baseline = box.center.y + size * 0.36f
        val inset = box.width * 0.025f
        val side = if (scene.rightToLeft) -inset else inset
        val number = type.layout(scene.locale.number(scene.monthNumber, 2), type.titleOf(scene), size)
        val name = type.fit(scene.monthName + "  " + scene.year, type.grid, size * 0.37f, box.width - number.size.width - inset * 4)
        letter(number, scene.start(box) + side, baseline, scene.style.ink, scene.atStart)
        letter(name, scene.end(box) - side, baseline, scene.style.accent, scene.atEnd)
        paintGrid(scene, geometry.grid, type)
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageCrop(art, geometry.art, HighBias)

    /** A breath of light or shade behind the clock, because skies and leaves are busy. */
    override fun DrawScope.paintOverArt(scene: MonthScene, geometry: PageGeometry) {
        if (geometry.topBar <= 0f || geometry.art.top > 0f) return
        val shade = if (isLightAtTop(scene.style, scene.art, sideBySide = false)) Color.White.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.36f)
        val height = geometry.topBar * 1.5f
        drawRect(
            Brush.verticalGradient(listOf(shade, shade.copy(alpha = 0f)), endY = height),
            size = Size(geometry.art.width, height),
        )
    }
}

/** A white card that fills the page up to where cut-out cats hold on to its top edge. */
object StandLayout : MonthLayout {
    /** The packs draw the edge of the card at this height of the art. */
    private const val EdgeInArt = 0.85f

    override fun geometry(room: PageRoom, rows: Int, monthNumber: Int, rightToLeft: Boolean, art: ArtFacts): PageGeometry {
        val bands = arrange(room, ArtRoom(least = 28f, ideal = 58f, most = 64f), titleHeight = 24f, rows)
        val edge = if (room.sideBySide) bands.art.top + bands.art.height * 0.62f else bands.art.bottom
        val drawn = art.bounds
        val width = minOf(
            bands.art.width / drawn.width,
            (edge - bands.art.top) * 0.97f / (EdgeInArt - drawn.top) * WideArt,
        ).coerceAtLeast(0f)
        val left = bands.art.center.x - drawn.center.x * width
        val top = edge - width / WideArt * EdgeInArt
        return PageGeometry(
            page = room.page,
            art = Rect(left, top, left + width, top + width / WideArt),
            title = bands.title,
            grid = bands.grid(rows, digit = 6.4f, weekday = 4.8f, rightToLeft),
            paper = Rect(0f, edge, room.page.width, room.page.height),
            topBar = room.clear.top,
        )
    }

    override fun isLightAtTop(style: MonthStyle, art: ArtFacts, sideBySide: Boolean): Boolean = suitsDarkIcons(style.backdrop)

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        val card = geometry.paper
        drawRect(scene.style.paper, card.topLeft, card.size)
        if (geometry.grid.top < card.top) {
            val left = geometry.title.left - geometry.title.width * 0.05f
            drawRect(scene.style.paper, Offset(left, geometry.topBar), Size(geometry.page.width - left, card.top + 1f - geometry.topBar))
        }
        val box = geometry.title
        val size = minOf(box.height * 0.44f, box.width * 0.115f)
        val title = type.fit(scene.monthName + "  " + scene.year, type.titleOf(scene), size, box.width * 0.94f)
        letter(title, box.center.x, box.top + box.height * 0.72f, scene.style.accent, Anchor.Center)
        paintGrid(scene, geometry.grid, type)
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageFit(art, geometry.art)
}

/** Two-ink print running off the page, over a flat, clashing block of dates. */
object SplitLayout : MonthLayout {
    override fun geometry(room: PageRoom, rows: Int, monthNumber: Int, rightToLeft: Boolean, art: ArtFacts): PageGeometry {
        val bands = arrange(room, ArtRoom(least = 34f, ideal = 78f, most = 79f, bleeds = true), titleHeight = 22f, rows)
        return PageGeometry(
            page = room.page,
            art = bands.art,
            title = bands.title,
            grid = bands.grid(rows, digit = 8.2f, weekday = 4.6f, rightToLeft),
            paper = Rect(Offset.Zero, room.page),
            topBar = room.clear.top,
        )
    }

    override fun isLightAtTop(style: MonthStyle, art: ArtFacts, sideBySide: Boolean): Boolean =
        if (sideBySide) suitsDarkIcons(style.paper) else art.topLight > 0.55f

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        paintTornFibres(geometry.page.width)
        drawRect(scene.style.paper)
        paintPosterTitle(scene, geometry.title, type)
        paintGrid(scene, geometry.grid, type)
    }

    /** The name is set as wide as the page, with the year standing on its side at the end of it. */
    private fun DrawScope.paintPosterTitle(scene: MonthScene, box: Rect, type: TypeCase) {
        val name = scene.monthName.uppercase()
        val size = minOf(box.height * 0.84f, box.width * 0.20f)
        val u = box.width / 100
        val baseline = box.center.y + size * 0.40f
        val inset = 1.5f * u
        val room = box.width - inset * 2 - size * 0.62f
        val natural = type.layout(name, type.titleOf(scene), size)
        val stretch = (room / natural.size.width).coerceIn(0.5f, 1.75f)
        val left = if (scene.rightToLeft) box.right - inset - natural.size.width * stretch else box.left + inset
        withTransform({ scale(stretch, 1f, Offset(left, 0f)) }) {
            letter(natural, left + 0.8f * u / stretch, baseline + 0.8f * u, scene.style.accent.copy(alpha = 0.45f))
            letter(natural, left, baseline, scene.style.ink)
        }
        val yearX = if (scene.rightToLeft) box.left + inset + size * 0.36f else box.right - inset
        withTransform({ rotate(-90f, Offset(yearX, baseline)) }) {
            letter(type.fit(scene.year, type.grid, size * 0.46f, size * 0.8f), yearX, baseline, scene.style.accent)
        }
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageCrop(art, geometry.art, HighBias)

    override fun DrawScope.paintOverArt(scene: MonthScene, geometry: PageGeometry) = paintGrain(geometry.page)
}

/** Gouache food and a month name that is lettered in a different way each month. */
object StripLayout : MonthLayout {
    /** Alternate months put the food above or below the dates, like a mixed set. */
    fun artOnTop(monthNumber: Int): Boolean = monthNumber % 2 == 0

    override fun geometry(room: PageRoom, rows: Int, monthNumber: Int, rightToLeft: Boolean, art: ArtFacts): PageGeometry {
        val bands = arrange(room, ArtRoom(least = 48f, ideal = 74f, most = 92f), titleHeight = 35f, rows, artOnTop(monthNumber))
        return PageGeometry(
            page = room.page,
            art = placeDrawing(art, bands.art, aspect = 1f),
            title = bands.title,
            grid = bands.grid(rows, digit = 7.6f, weekday = 5f, rightToLeft),
            paper = Rect(Offset.Zero, room.page),
            topBar = room.clear.top,
        )
    }

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        drawRect(scene.style.paper)
        paintTitleTreatment(scene, geometry.title, type)
        paintGrid(scene, geometry.grid, type)
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageFit(art, geometry.art)
}
