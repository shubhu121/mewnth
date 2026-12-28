package app.mewnth.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import app.mewnth.theme.LayoutKind
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** What a vertical swipe does. A horizontal swipe always turns the page. */
enum class VerticalSwipe { None, UpIsNext, DownIsNext }

/**
 * How a page moves as the months go by. Offset 0 is the page being read, positive offsets are months still to come, and
 * a page leaves as its offset goes from 0 to -1. A resting page fills the screen; it only becomes a sheet of paper, with
 * corners, a shadow, and other pages behind it, while it is moving. Only layer properties change, so nothing is redrawn.
 */
abstract class PageMotion(val hapticSteps: Int, val verticalSwipe: VerticalSwipe = VerticalSwipe.None) {
    /** Moves a page of [size] that is leaving. [t] goes from 0, at rest, to 1, gone. */
    abstract fun GraphicsLayerScope.leave(t: Float, size: Size)

    open fun showsBack(offset: Float): Boolean = false

    fun isVisible(offset: Float): Boolean = offset > -1f && offset < 1f

    /** How far the art has risen from behind the paper: 0 is hidden, 1 is in place. */
    open fun artRise(offset: Float): Float = 1f
}

fun motionFor(layout: LayoutKind): PageMotion = when (layout) {
    LayoutKind.Card -> CardFlip
    LayoutKind.Postcard -> PostcardToss
    LayoutKind.Stand -> StandLift
    LayoutKind.Split -> PadTear
    LayoutKind.Strip -> RingSwing
}

private fun phase(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun smooth(t: Float): Float = t * t * (3 - 2 * t)

/** Pick the card up, turn it over to see the drawing on its back, and put it aside. */
private object CardFlip : PageMotion(hapticSteps = 2) {
    override fun GraphicsLayerScope.leave(t: Float, size: Size) {
        val lift = sin(PI.toFloat() * t)
        cameraDistance = 18f
        rotationY = -180f * smooth(phase(t, 0f, 0.62f))
        scaleX = 1f - 0.14f * lift
        scaleY = scaleX
        translationX = -size.width * 1.15f * phase(t, 0.24f, 1f).pow(1.7f)
        rotationZ = -5f * smooth(t)
    }

    override fun showsBack(offset: Float): Boolean = offset < 0 && smooth(phase(-offset, 0f, 0.62f)) > 0.5f
}

/** Slide the top postcard off the pile. */
private object PostcardToss : PageMotion(hapticSteps = 2) {
    override fun GraphicsLayerScope.leave(t: Float, size: Size) {
        transformOrigin = TransformOrigin(0.5f, 0.9f)
        val grip = 1f - 0.06f * phase(t, 0f, 0.2f)
        scaleX = grip
        scaleY = grip
        translationX = -size.width * 1.5f * t
        translationY = size.height * 0.05f * t * t
        rotationZ = -17f * t
    }
}

/** Lift the card away. The next cats climb up behind the edge of theirs. */
private object StandLift : PageMotion(hapticSteps = 3, verticalSwipe = VerticalSwipe.UpIsNext) {
    override fun GraphicsLayerScope.leave(t: Float, size: Size) {
        transformOrigin = TransformOrigin(0.5f, 1f)
        translationY = -size.height * 1.12f * t.pow(1.25f)
        rotationZ = 8f * sin(PI.toFloat() * t * 0.6f)
    }

    override fun artRise(offset: Float): Float = 1f - smooth(phase(offset, 0f, 0.75f))
}

/** Tear along the perforation from the right, then let the sheet drop. */
private object PadTear : PageMotion(hapticSteps = 14, verticalSwipe = VerticalSwipe.DownIsNext) {
    override fun GraphicsLayerScope.leave(t: Float, size: Size) {
        val fall = phase(t, 0.38f, 1f)
        transformOrigin = TransformOrigin(0f, 0f)
        rotationZ = 6f * smooth(phase(t, 0f, 0.45f)) + 12f * fall
        translationY = size.height * 1.12f * fall * fall + size.width * 0.03f * phase(t, 0f, 0.2f)
        translationX = size.width * 0.10f * fall
    }
}

/** Swing the strip out from where it hangs, and take it off. */
private object RingSwing : PageMotion(hapticSteps = 3) {
    override fun GraphicsLayerScope.leave(t: Float, size: Size) {
        transformOrigin = TransformOrigin(0.5f, 0f)
        rotationZ = 74f * t.pow(0.9f)
        translationX = -size.width * 0.95f * t.pow(1.6f)
        translationY = -size.width * 0.18f * t
    }
}
