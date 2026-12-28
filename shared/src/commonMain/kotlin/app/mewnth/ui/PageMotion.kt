package app.mewnth.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * How a page moves as the months go by, in every theme: pick the card up, turn it over to see the drawing on its back,
 * and put it aside. Offset 0 is the page being read, positive offsets are months still to come, and a page leaves as its
 * offset goes from 0 to -1. A resting page fills the screen; it only becomes a card, with corners, a shadow, and another
 * page behind it, while it is moving. Only layer properties change, so nothing is redrawn.
 */
object PageMotion {
    const val HapticSteps = 2

    /** Moves a page of [size] that is leaving. [t] goes from 0, at rest, to 1, gone. */
    fun GraphicsLayerScope.leave(t: Float, size: Size) {
        val lift = sin(PI.toFloat() * t)
        cameraDistance = 18f
        rotationY = -180f * smooth(phase(t, 0f, 0.62f))
        scaleX = 1f - 0.14f * lift
        scaleY = scaleX
        translationX = -size.width * 1.15f * phase(t, 0.24f, 1f).pow(1.7f)
        rotationZ = -5f * smooth(t)
    }

    fun showsBack(offset: Float): Boolean = offset < 0 && smooth(phase(-offset, 0f, 0.62f)) > 0.5f

    fun isVisible(offset: Float): Boolean = offset > -1f && offset < 1f
}

private fun phase(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun smooth(t: Float): Float = t * t * (3 - 2 * t)
