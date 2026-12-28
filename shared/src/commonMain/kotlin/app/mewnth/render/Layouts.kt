package app.mewnth.render

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp

private val Rect.local: Rect get() = Rect(Offset.Zero, size)

/** A saturated pocket card with rounded corners and a drawing on its back. */
object CardLayout : MonthLayout {
    override fun geometry(desk: Size, rows: Int, monthNumber: Int, rightToLeft: Boolean): PageGeometry {
        val page = fitPage(desk, 100f, 168f)
        val u = page.width / 100
        val pitch = if (rows > 5) 10.9f * u else 12.4f * u
        return PageGeometry(
            page = page,
            art = Rect(Offset(2 * u, 6 * u), Size(96 * u, 54 * u)),
            grid = GridMetrics(
                left = 6.4f * u,
                top = 96.5f * u,
                cell = Size(12.46f * u, pitch),
                weekdayCenter = 90 * u,
                digitSize = 7.6f * u,
                weekdaySize = 5.8f * u,
                rightToLeft = rightToLeft,
            ),
            paper = page.local,
        )
    }

    override fun paperShape(geometry: PageGeometry): Shape = RoundedCornerShape(geometry.page.width * 0.075f)

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        val u = geometry.page.width / 100
        drawRoundRect(scene.style.paper, size = geometry.page.size, cornerRadius = CornerRadius(7.5f * u))
        val year = type.layout(scene.year, type.grid, 7f * u)
        val name = type.fit(scene.monthName, type.titleOf(scene), 14.5f * u, 80 * u - year.size.width)
        val start = if (scene.rightToLeft) Anchor.End else Anchor.Start
        val end = if (scene.rightToLeft) Anchor.Start else Anchor.End
        letter(name, if (scene.rightToLeft) 91 * u else 9 * u, 77 * u, scene.style.accent, start)
        letter(year, if (scene.rightToLeft) 10 * u else 90 * u, 77 * u, scene.style.ink, end)
        paintGrid(scene, geometry.grid, type)
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageFit(art, geometry.art)
}

/** Cream postcard: a painting with a white border, and a big month number beside the dates. */
object PostcardLayout : MonthLayout {
    override fun geometry(desk: Size, rows: Int, monthNumber: Int, rightToLeft: Boolean): PageGeometry {
        val page = fitPage(desk, 100f, 158f)
        val u = page.width / 100
        val pitch = if (rows > 5) 9.3f * u else 10.8f * u
        return PageGeometry(
            page = page,
            art = Rect(Offset(3 * u, 3 * u), Size(94 * u, 75.2f * u)),
            grid = GridMetrics(
                left = if (rightToLeft) 4 * u else 29 * u,
                top = 94 * u,
                cell = Size(9.6f * u, pitch),
                weekdayCenter = 88 * u,
                digitSize = 5.2f * u,
                weekdaySize = 4 * u,
                rightToLeft = rightToLeft,
            ),
            paper = page.local,
        )
    }

    override fun paperShape(geometry: PageGeometry): Shape = RoundedCornerShape(geometry.page.width * 0.045f)

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        val u = geometry.page.width / 100
        val style = scene.style
        drawRoundRect(style.paper, size = geometry.page.size, cornerRadius = CornerRadius(4.5f * u))
        val x = if (scene.rightToLeft) 94 * u else 6 * u
        val anchor = if (scene.rightToLeft) Anchor.End else Anchor.Start
        letter(type.fit(scene.locale.number(scene.monthNumber, 2), type.titleOf(scene), 19 * u, 22 * u), x, 100 * u, style.ink, anchor)
        letter(type.fit(scene.monthName, type.grid, 5 * u, 22 * u), x, 107.5f * u, style.accent, anchor)
        scene.notes.take(4).forEachIndexed { index, note ->
            val baseline = (121 + index * 8f) * u
            val dot = if (scene.rightToLeft) x - 1.2f * u else x + 1.2f * u
            drawCircle(style.accent, 1.1f * u, Offset(dot, baseline - 1.2f * u))
            val text = scene.locale.number(note.startDate.day) + "  " + note.title
            val textX = if (scene.rightToLeft) x - 4 * u else x + 4 * u
            letter(type.layout(text, type.grid, 3.5f * u, 18 * u), textX, baseline, style.ink, anchor)
        }
        paintGrid(scene, geometry.grid, type)
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) {
        val u = geometry.page.width / 100
        val window = Path().apply { addRoundRect(RoundRect(geometry.art, CornerRadius(3 * u))) }
        clipPath(window) { imageCrop(art, geometry.art) }
    }

    override fun DrawScope.paintOverArt(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        val u = geometry.page.width / 100
        val year = type.layout(scene.year, type.grid, 4 * u)
        val pill = Size(year.size.width + 5 * u, 7 * u)
        val left = if (scene.rightToLeft) 94 * u - pill.width else 6 * u
        drawRoundRect(scene.style.paper, Offset(left, 6 * u), pill, CornerRadius(pill.height / 2))
        letter(year, left + pill.width / 2, 6 * u + pill.height / 2 + 1.5f * u, scene.style.ink, Anchor.Center)
    }
}

/** White card on an easel, with cut-out cats holding on to its top edge. */
object StandLayout : MonthLayout {
    private const val CardTop = 47.8f
    private const val CardHeight = 102f

    override fun geometry(desk: Size, rows: Int, monthNumber: Int, rightToLeft: Boolean): PageGeometry {
        val whole = fitPage(desk, 100f, CardTop + CardHeight + 14f)
        val u = whole.width / 100
        val page = Rect(whole.topLeft, Size(100 * u, (CardTop + CardHeight) * u))
        val pitch = if (rows > 5) 9.7f * u else 11.4f * u
        return PageGeometry(
            page = page,
            art = Rect(Offset.Zero, Size(100 * u, 56.25f * u)),
            grid = GridMetrics(
                left = 7 * u,
                top = (CardTop + 38f) * u,
                cell = Size(12.28f * u, pitch),
                weekdayCenter = (CardTop + 32.5f) * u,
                digitSize = 6.2f * u,
                weekdaySize = 4.8f * u,
                rightToLeft = rightToLeft,
            ),
            paper = Rect(Offset(0f, CardTop * u), Size(100 * u, CardHeight * u)),
        )
    }

    override fun paperShape(geometry: PageGeometry): Shape = RoundedCornerShape(geometry.page.width * 0.02f)

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        val u = geometry.page.width / 100
        val card = geometry.paper
        drawRoundRect(scene.style.paper, card.topLeft, card.size, CornerRadius(2 * u))
        val title = scene.monthName + "  " + scene.year
        letter(type.fit(title, type.titleOf(scene), 9 * u, 82 * u), 50 * u, card.top + 22 * u, scene.style.accent, Anchor.Center)
        paintGrid(scene, geometry.grid, type)
        val confetti = scene.style.accent.copy(alpha = 0.55f)
        listOf(5f to 16f, 95f to 27f, 5f to 52f, 95.5f to 70f, 50f to 97f).forEach { (x, y) ->
            paw(Offset(x * u, card.top + y * u), 1.5f * u, confetti)
        }
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageFit(art, geometry.art)

    fun floor(geometry: PageGeometry): Float = geometry.page.bottom + geometry.page.width * 0.10f

    override fun DrawScope.paintBehind(accent: Color, geometry: PageGeometry) {
        val u = geometry.page.width / 100
        val floor = floor(geometry)
        val wood = lerp(accent, Color.Black, 0.18f)
        val center = geometry.page.center.x
        drawRoundRect(wood, Offset(center - 5 * u, geometry.page.top + 40 * u), Size(10 * u, 40 * u), CornerRadius(4 * u))
        for (side in listOf(-1f, 1f)) {
            val left = center + side * 30.5f * u - 5.8f * u
            drawRoundRect(wood, Offset(left, geometry.page.bottom - 6 * u), Size(11.6f * u, floor - geometry.page.bottom + 6 * u), CornerRadius(3 * u))
        }
    }

    override fun DrawScope.paintInFront(accent: Color, geometry: PageGeometry) {
        val u = geometry.page.width / 100
        for (side in listOf(-1f, 1f)) {
            val left = geometry.page.center.x + side * 30.5f * u - 7.3f * u
            val lip = Offset(left, geometry.page.bottom - 5.2f * u)
            drawRoundRect(Color.Black.copy(alpha = 0.14f), lip + Offset(0f, 0.8f * u), Size(14.6f * u, 8 * u), CornerRadius(1.8f * u))
            drawRoundRect(lerp(accent, Color.White, 0.22f), lip, Size(14.6f * u, 8 * u), CornerRadius(1.8f * u))
        }
    }
}

/** Two-ink print over a flat, clashing block of dates, on a pad with a perforated edge. */
object SplitLayout : MonthLayout {
    override fun geometry(desk: Size, rows: Int, monthNumber: Int, rightToLeft: Boolean): PageGeometry {
        val page = fitPage(desk, 100f, 174f, margin = 0.055f)
        val u = page.width / 100
        val pitch = if (rows > 5) 10.2f * u else 11.8f * u
        return PageGeometry(
            page = page,
            art = Rect(Offset.Zero, Size(100 * u, 80 * u)),
            grid = GridMetrics(
                left = 5 * u,
                top = 110 * u,
                cell = Size(12.86f * u, pitch),
                weekdayCenter = 105 * u,
                digitSize = 7.8f * u,
                weekdaySize = 4.4f * u,
                rightToLeft = rightToLeft,
            ),
            paper = page.local,
        )
    }

    override fun paperShape(geometry: PageGeometry): Shape = RectangleShape

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        paintTornFibres(geometry.page.width)
        drawRect(scene.style.paper, size = geometry.page.size)
        paintPosterTitle(scene, geometry.page.width / 100, type)
        paintGrid(scene, geometry.grid, type)
    }

    /** The name is set as wide as the sheet, with the year standing on its side at the end of it. */
    private fun DrawScope.paintPosterTitle(scene: MonthScene, u: Float, type: TypeCase) {
        val name = scene.monthName.uppercase()
        val font = type.titleOf(scene)
        val natural = type.layout(name, font, 17 * u)
        val stretch = (81 * u / natural.size.width).coerceIn(0.6f, 1.75f)
        val left = if (scene.rightToLeft) 95 * u - natural.size.width * stretch else 5 * u
        withTransform({ scale(stretch, 1f, Offset(left, 0f)) }) {
            letter(natural, left + 0.7f * u / stretch, 98.4f * u, scene.style.accent.copy(alpha = 0.45f))
            letter(natural, left, 97.7f * u, scene.style.ink)
        }
        val yearX = if (scene.rightToLeft) 11 * u else 94.6f * u
        withTransform({ rotate(-90f, Offset(yearX, 97.7f * u)) }) {
            letter(type.layout(scene.year, type.grid, 7.2f * u), yearX, 97.7f * u, scene.style.accent)
        }
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageCrop(art, geometry.art)

    override fun DrawScope.paintOverArt(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        paintGrain(geometry.page.size)
    }

    override fun DrawScope.paintInFront(accent: Color, geometry: PageGeometry) {
        val u = geometry.page.width / 100
        val page = geometry.page
        val stub = Rect(page.left, page.top - 5 * u, page.right, page.top + 0.4f * u)
        drawRoundRect(
            lerp(accent, Color.Black, 0.12f),
            stub.topLeft,
            stub.size,
            CornerRadius(0.8f * u),
        )
        for (i in 0..1) {
            val x = page.left + page.width * (0.25f + 0.5f * i)
            drawRoundRect(Color.White.copy(alpha = 0.65f), Offset(x - 5 * u, page.top - 2.9f * u), Size(10 * u, 1.1f * u), CornerRadius(u))
        }
    }
}

/** Tall strip on a key ring. The month name is lettered in a different way each month. */
object StripLayout : MonthLayout {
    private const val Height = 236f

    /** Alternate months put the food above or below the dates, like a mixed set. */
    fun artOnTop(monthNumber: Int): Boolean = monthNumber % 2 == 0

    override fun geometry(desk: Size, rows: Int, monthNumber: Int, rightToLeft: Boolean): PageGeometry {
        val page = fitPage(desk, 100f, Height, margin = 0.035f, maxWidth = 0.8f)
        val u = page.width / 100
        val artTop = if (artOnTop(monthNumber)) 13f else 136f
        val textTop = if (artOnTop(monthNumber)) 109f else 12f
        val pitch = if (rows > 5) 11.8f * u else 13.6f * u
        return PageGeometry(
            page = page,
            art = Rect(Offset(2 * u, artTop * u), Size(96 * u, 96 * u)),
            grid = GridMetrics(
                left = 6 * u,
                top = (textTop + 49) * u,
                cell = Size(12.57f * u, pitch),
                weekdayCenter = (textTop + 43.5f) * u,
                digitSize = 8.4f * u,
                weekdaySize = 5.4f * u,
                rightToLeft = rightToLeft,
            ),
            paper = page.local,
        )
    }

    override fun paperShape(geometry: PageGeometry): Shape = RoundedCornerShape(geometry.page.width * 0.015f)

    override fun DrawScope.paintPaper(scene: MonthScene, geometry: PageGeometry, type: TypeCase) {
        val u = geometry.page.width / 100
        drawRoundRect(scene.style.paper, size = geometry.page.size, cornerRadius = CornerRadius(1.5f * u))
        val top = if (artOnTop(scene.monthNumber)) 109 * u else 12 * u
        paintTitleTreatment(scene, Rect(Offset(6 * u, top), Size(88 * u, 36 * u)), type)
        paintGrid(scene, geometry.grid, type)
        drawCircle(Color.Black.copy(alpha = 0.30f), 3 * u, Offset(50 * u, 6 * u))
    }

    override fun DrawScope.paintArt(scene: MonthScene, geometry: PageGeometry, art: ImageBitmap) =
        imageFit(art, geometry.art)
}
