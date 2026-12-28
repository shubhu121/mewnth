package app.mewnth.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import kotlinx.serialization.Serializable

/** Measured from a month's art by tools/art_facts.py, so a page can be laid out before the art has loaded. */
@Immutable
@Serializable
data class ArtFacts(
    private val left: Float = 0f,
    private val top: Float = 0f,
    private val right: Float = 1f,
    private val bottom: Float = 1f,
    /** Brightness of the top edge, where the status bar goes: 0 is black, 1 is white. */
    val topLight: Float = 1f,
) {
    /** The drawn part of the picture, as shares of its width and height. */
    val bounds: Rect get() = Rect(left, top, right, bottom)
}
