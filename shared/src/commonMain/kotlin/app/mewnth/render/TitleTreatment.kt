package app.mewnth.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontFamily
import kotlin.math.PI
import kotlin.math.sin

/** Letters the month name in one of twelve ways, so a strip is recognisable before it is read. */
internal fun DrawScope.paintTitleTreatment(scene: MonthScene, room: Rect, type: TypeCase) {
    val scale = minOf(room.width / 88, room.height / 38)
    val box = Rect(Offset(room.center.x - 44 * scale, room.top + (room.height - 37 * scale) / 2), Size(88 * scale, 37 * scale))
    val name = scene.monthName
    val font = type.titleOf(scene)
    val accent = scene.style.accent
    val ink = scene.style.ink
    val unit = box.width / 88
    val base = box.top + 25 * unit
    if (!name.all(::canStandAlone)) {
        val word = type.fit(name, font, 26 * unit, box.width)
        letter(word, box.center.x, base, accent, Anchor.Center)
        year(scene, box, type, ink)
        return
    }
    when (scene.monthNumber) {
        1 -> stretched(type, font, name.uppercase(), box, base, accent, height = 1.45f)
        2 -> letters(type, font, name, box, base, 27 * unit) { index, _ ->
            LetterMove(lift = if (index % 2 == 0) 2.4f * unit else -1.6f * unit, turn = if (index % 2 == 0) -5f else 5f, color = accent)
        }
        3 -> {
            skewed(type, font, name, box, base, accent)
            swash(box, base + 5 * unit, unit, ink)
        }
        4 -> outlined(type, font, name, box, base, accent, ink, unit)
        5 -> letters(type, font, name.uppercase(), box, base, 34 * unit) { index, _ ->
            LetterMove(color = if (index % 2 == 0) accent else ink, turn = if (index == 1) -8f else 0f)
        }
        6 -> letters(type, font, name, box, base, 28 * unit) { _, t ->
            LetterMove(lift = 8 * unit * (1 - (2 * t - 1) * (2 * t - 1)) - 2 * unit, turn = 22f * (t - 0.5f), color = accent)
        }
        7 -> withTransform({ rotate(-7f, box.center) }) {
            letter(type.fit(name, font, 28 * unit, box.width), box.center.x, base - unit, accent, Anchor.Center)
        }
        8 -> stretched(type, font, name.lowercase(), box, base, accent, height = 0.9f)
        9 -> extruded(type, font, name, box, base, accent, ink, unit)
        10 -> letters(type, font, name, box, base, 27 * unit) { index, _ ->
            LetterMove(scale = if (index % 2 == 0) 1.22f else 0.86f, color = if (index % 2 == 0) accent else ink)
        }
        11 -> letters(type, font, name.uppercase(), box, base, 20 * unit) { index, _ ->
            LetterMove(color = scene.style.paper, tile = if (index % 2 == 0) accent else ink, turn = if (index % 2 == 0) -4f else 3f)
        }
        else -> letters(type, font, name, box, base, 27 * unit) { _, t ->
            LetterMove(lift = 4 * unit * sin(t * 2 * PI.toFloat()), color = accent)
        }
    }
    year(scene, box, type, ink)
}

private class LetterMove(
    val lift: Float = 0f,
    val turn: Float = 0f,
    val scale: Float = 1f,
    val color: Color,
    val tile: Color? = null,
)

/** Joined and stacking scripts lose their shape when split into letters, so those months are set as one word. */
private fun canStandAlone(char: Char): Boolean = char.code < 0x0590 || char.code in 0x1E00..0x1FFF ||
    char.code in 0x3040..0x30FF || char.code in 0x3400..0x9FFF || char.code in 0xAC00..0xD7A3

private fun DrawScope.letters(
    type: TypeCase,
    font: FontFamily,
    word: String,
    box: Rect,
    baseline: Float,
    size: Float,
    move: (index: Int, position: Float) -> LetterMove,
) {
    val natural = word.map { type.layout(it.toString(), font, size).size.width.toFloat() }.sum()
    val fitted = size * minOf(1f, box.width * 0.94f / natural)
    val glyphs = word.map { type.layout(it.toString(), font, fitted) }
    val gap = if (word.length > 1) minOf(fitted * 0.10f, (box.width - glyphs.sumOf { it.size.width }) / (word.length - 1)).coerceAtLeast(0f) else 0f
    var x = box.center.x - (glyphs.sumOf { it.size.width } + gap * (word.length - 1)) / 2
    glyphs.forEachIndexed { index, glyph ->
        val how = move(index, if (word.length > 1) index / (word.length - 1f) else 0.5f)
        val center = Offset(x + glyph.size.width / 2f, baseline - fitted * 0.35f - how.lift)
        withTransform({
            rotate(how.turn, center)
            scale(how.scale, how.scale, Offset(center.x, baseline))
        }) {
            how.tile?.let {
                val tile = Size(glyph.size.width + gap * 0.7f, fitted * 1.22f)
                drawRoundRect(it, center - Offset(tile.width, tile.height) / 2f, tile, CornerRadius(fitted * 0.12f))
            }
            letter(glyph, center.x, baseline - how.lift, how.color, Anchor.Center)
        }
        x += glyph.size.width + gap
    }
}

private fun DrawScope.stretched(type: TypeCase, font: FontFamily, word: String, box: Rect, baseline: Float, color: Color, height: Float) {
    val glyphs = type.layout(word, font, box.width * 0.24f)
    val wide = box.width / glyphs.size.width
    val tall = (box.width * 0.26f / (box.width * 0.24f)) * height
    withTransform({ scale(wide, tall, Offset(box.left, baseline)) }) { letter(glyphs, box.left, baseline, color) }
}

private fun DrawScope.skewed(type: TypeCase, font: FontFamily, word: String, box: Rect, baseline: Float, color: Color) {
    withTransform({
        transform(androidx.compose.ui.graphics.Matrix().apply {
            values[androidx.compose.ui.graphics.Matrix.SkewX] = -0.28f
            values[androidx.compose.ui.graphics.Matrix.TranslateX] = 0.28f * baseline
        })
    }) {
        letter(type.fit(word, font, box.width * 0.33f, box.width * 0.9f), box.center.x, baseline, color, Anchor.Center)
    }
}

private fun DrawScope.swash(box: Rect, y: Float, unit: Float, color: Color) {
    val path = Path().apply {
        moveTo(box.left + 4 * unit, y)
        cubicTo(box.left + 26 * unit, y - 4 * unit, box.left + 44 * unit, y + 4 * unit, box.left + 58 * unit, y)
    }
    drawPath(path, color, style = Stroke(1.2f * unit, cap = StrokeCap.Round))
}

private fun DrawScope.outlined(type: TypeCase, font: FontFamily, word: String, box: Rect, baseline: Float, fill: Color, line: Color, unit: Float) {
    val glyphs = type.fit(word, font, 30 * unit, box.width * 0.94f)
    letter(glyphs, box.center.x + 1.6f * unit, baseline + 1.6f * unit, fill, Anchor.Center)
    letter(glyphs, box.center.x, baseline, line, Anchor.Center, Stroke(0.9f * unit, join = StrokeJoin.Round))
}

private fun DrawScope.extruded(type: TypeCase, font: FontFamily, word: String, box: Rect, baseline: Float, face: Color, side: Color, unit: Float) {
    val glyphs = type.fit(word, font, 28 * unit, box.width * 0.92f)
    for (step in 5 downTo 1) {
        letter(glyphs, box.center.x + step * 0.5f * unit, baseline + step * 0.5f * unit, side, Anchor.Center)
    }
    letter(glyphs, box.center.x, baseline, face, Anchor.Center)
}

private fun DrawScope.year(scene: MonthScene, box: Rect, type: TypeCase, color: Color) {
    val unit = box.width / 88
    // Beside whichever end of the name has nothing hanging below the line.
    val atStart = scene.monthNumber in listOf(1, 2, 8, 10)
    letter(
        type.layout(scene.year, type.grid, 6.8f * unit),
        if (atStart) box.left + unit else box.right - unit,
        box.top + 36.6f * unit,
        color,
        if (atStart) Anchor.Start else Anchor.End,
    )
}
