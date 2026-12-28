package app.mewnth.render

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

fun contrast(a: Color, b: Color): Float {
    val light = maxOf(a.luminance(), b.luminance())
    val dark = minOf(a.luminance(), b.luminance())
    return (light + 0.05f) / (dark + 0.05f)
}

/** Android's dark status and navigation icons are not solid black. */
private val DarkIcon = Color(0x99000000)

/** Whether dark system icons can be told from [paper] better than white ones. */
fun suitsDarkIcons(paper: Color): Boolean =
    contrast(DarkIcon.compositeOver(paper), paper) > contrast(Color.White, paper)
