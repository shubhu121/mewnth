package app.mewnth.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import app.mewnth.theme.LayoutKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/** What a vertical swipe does. A horizontal swipe always turns the page. */
enum class VerticalSwipe { None, UpIsNext, DownIsNext }

/**
 * How a page moves as the months go by. Offset 0 is the page being read, positive offsets are months still in the
 * pile, and a page leaves as its offset goes from 0 to -1. Only layer properties change, so nothing is redrawn.
 */
abstract class PageMotion(val hapticSteps: Int, val verticalSwipe: VerticalSwipe = VerticalSwipe.None) {
    abstract fun GraphicsLayerScope.move(offset: Float, index: Int, desk: Size, page: Rect)

    open fun depth(offset: Float): Float = -offset

    open fun showsBack(offset: Float): Boolean = false

    open fun isVisible(offset: Float): Boolean = offset > -1f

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

/** Loose cards never lie quite square, and each keeps its own angle. */
private fun GraphicsLayerScope.restInPile(offset: Float, index: Int) {
    val amount = offset.coerceIn(0f, 1f)
    val tilt = ((index * 7).mod(5) - 2).let { if (it == 0) 2.4f else it * 1.3f }
    rotationZ = tilt * amount
    translationX = tilt * 1.6f * density * amount
    translationY = 3f * density * amount
}

/** Pick the card up, turn it over to see the drawing on its back, and put it aside. */
private object CardFlip : PageMotion(hapticSteps = 2) {
    override fun GraphicsLayerScope.move(offset: Float, index: Int, desk: Size, page: Rect) {
        if (offset >= 0) return restInPile(offset, index)
        val t = -offset
        cameraDistance = 16f
        rotationY = -180f * smooth(phase(t, 0f, 0.62f))
        val lift = sin(PI.toFloat() * t)
        scaleX = 1f + 0.05f * lift
        scaleY = scaleX
        translationX = -(page.right * 1.12f) * phase(t, 0.24f, 1f).pow(1.7f)
        translationY = -page.height * 0.04f * lift
        rotationZ = -5f * smooth(t)
    }

    override fun showsBack(offset: Float): Boolean = offset < 0 && smooth(phase(-offset, 0f, 0.62f)) > 0.5f
}

/** Slide the top postcard off the pile. */
private object PostcardToss : PageMotion(hapticSteps = 2) {
    override fun GraphicsLayerScope.move(offset: Float, index: Int, desk: Size, page: Rect) {
        if (offset >= 0) return restInPile(offset, index)
        val t = -offset
        transformOrigin = TransformOrigin(0.5f, 0.9f)
        translationX = -page.right * 1.35f * t
        translationY = page.height * 0.05f * t * t
        rotationZ = -17f * t
    }
}

/** Lift the card off the easel. The next cats climb up behind the edge of theirs. */
private object StandLift : PageMotion(hapticSteps = 3, verticalSwipe = VerticalSwipe.UpIsNext) {
    override fun GraphicsLayerScope.move(offset: Float, index: Int, desk: Size, page: Rect) {
        if (offset >= 0) return
        val t = -offset
        transformOrigin = TransformOrigin(0.5f, 1f)
        translationY = -(page.bottom * 1.15f) * t.pow(1.25f)
        rotationZ = 9f * sin(PI.toFloat() * t * 0.6f)
    }

    override fun artRise(offset: Float): Float = 1f - smooth(phase(offset, 0f, 0.75f))
}

/** Tear along the perforation from the right, then let the sheet drop. */
private object PadTear : PageMotion(hapticSteps = 14, verticalSwipe = VerticalSwipe.DownIsNext) {
    override fun GraphicsLayerScope.move(offset: Float, index: Int, desk: Size, page: Rect) {
        if (offset >= 0) return
        val t = -offset
        val fall = phase(t, 0.38f, 1f)
        transformOrigin = TransformOrigin(0f, 0f)
        rotationZ = 6f * smooth(phase(t, 0f, 0.45f)) + 12f * fall
        translationY = (desk.height - page.top) * 1.15f * fall * fall
        translationX = page.width * 0.10f * fall
    }
}

/** Swing the strip out on its ring and tuck it behind the others. */
private object RingSwing : PageMotion(hapticSteps = 3) {
    private const val Fan = 6.5f

    override fun GraphicsLayerScope.move(offset: Float, index: Int, desk: Size, page: Rect) {
        transformOrigin = TransformOrigin(0.5f, 6f / 236f)
        val swing = if (offset in -1f..0f) 58f * sin(PI.toFloat() * -offset) else 0f
        rotationZ = swing - Fan * offset
    }

    override fun depth(offset: Float): Float = when {
        offset > -0.5f && offset <= 0f -> 1f
        offset < 0f -> -abs(offset) - 0.05f
        else -> -offset
    }

    override fun isVisible(offset: Float): Boolean = abs(offset) < 2.6f
}
