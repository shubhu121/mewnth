package app.mewnth.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.theme.MonthStyle
import kotlin.math.roundToInt

/**
 * Lays out the lettering of one theme and keeps the results. Every month draws the same digits, so after the
 * first page only its title is new, which keeps recording a page inside a frame.
 */
class TypeCase(
    fontResolver: FontFamily.Resolver,
    density: Density,
    private val direction: LayoutDirection,
    val title: FontFamily,
    val grid: FontFamily,
    private val monthTitle: (MonthStyle, String) -> FontFamily = { _, _ -> title },
) {
    private val pixelsPerSp = Density(density.density, 1f)
    private val measurer = TextMeasurer(fontResolver, pixelsPerSp, direction, LocaleList.current, cacheSize = 0)
    private val layouts = HashMap<Key, TextLayoutResult>()

    fun layout(text: String, font: FontFamily, size: Float, maxWidth: Float = Float.POSITIVE_INFINITY): TextLayoutResult {
        val key = Key(text, font, (size * 4).roundToInt(), if (maxWidth.isFinite()) maxWidth.roundToInt() else -1)
        layouts[key]?.let { return it }
        if (layouts.size > MaxLayouts) layouts.clear()
        val fontSize = with(pixelsPerSp) { size.toSp() }
        return measurer.measure(
            text = text,
            style = TextStyle(fontFamily = font, fontSize = fontSize),
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = 1,
            constraints = if (maxWidth.isFinite()) Constraints(maxWidth = maxWidth.roundToInt().coerceAtLeast(1)) else Constraints(),
            layoutDirection = direction,
        ).also { layouts[key] = it }
    }

    fun titleOf(scene: MonthScene): FontFamily = monthTitle(scene.style, scene.monthName)

    /** The largest size up to [size] at which [text] is no wider than [width]. */
    fun fit(text: String, font: FontFamily, size: Float, width: Float): TextLayoutResult {
        val full = layout(text, font, size)
        return if (full.size.width <= width) full else layout(text, font, size * width / full.size.width * 0.99f)
    }

    private data class Key(val text: String, val font: FontFamily, val size: Int, val maxWidth: Int)

    private companion object {
        const val MaxLayouts = 600
    }
}

enum class Anchor { Start, Center, End }

/** Draws lettering by its baseline, because the hand-drawn fonts have uneven line boxes. */
fun DrawScope.letter(
    layout: TextLayoutResult,
    x: Float,
    baseline: Float,
    color: Color,
    anchor: Anchor = Anchor.Start,
    style: DrawStyle = Fill,
) {
    val left = when (anchor) {
        Anchor.Start -> x
        Anchor.Center -> x - layout.size.width / 2f
        Anchor.End -> x - layout.size.width
    }
    drawText(layout, color, Offset(left, baseline - layout.firstBaseline), drawStyle = style)
}

/** Centres digits on [center] by their height above the baseline. */
fun DrawScope.digits(layout: TextLayoutResult, center: Offset, fontSize: Float, color: Color) =
    letter(layout, center.x, center.y + fontSize * 0.35f, color, Anchor.Center)
