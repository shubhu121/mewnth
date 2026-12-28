package app.mewnth.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.mewnth.data.ThemeLibrary
import app.mewnth.data.rememberImage
import app.mewnth.resources.Res
import app.mewnth.resources.close
import app.mewnth.resources.sticker_hint
import app.mewnth.resources.sticker_picked_hint
import app.mewnth.theme.ThemePack
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** The sticker being carried: dragged under a finger, or picked with a tap and waiting for a date. */
@Stable
class StickerHand {
    var picked by mutableStateOf<String?>(null)
    var dragged by mutableStateOf<String?>(null)
    var position by mutableStateOf(Offset.Zero)

    fun putBack() {
        picked = null
        dragged = null
    }
}

/** Every pack's stickers, starting with the ones that match the current theme. */
fun ThemeLibrary.stickers(first: ThemePack): List<String> =
    (listOf(first.id) + (ids - first.id)).map(::pack).flatMap { pack -> pack.stickers.map { "${pack.id}/$it" } }

@Composable
fun StickerTray(
    themes: ThemeLibrary,
    first: ThemePack,
    hand: StickerHand,
    onDrop: (image: String, rootPosition: Offset) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stickers = remember(first.id) { themes.stickers(first) }
    Column(
        modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.shapes.extraLarge.copy(
                bottomStart = androidx.compose.foundation.shape.ZeroCornerSize,
                bottomEnd = androidx.compose.foundation.shape.ZeroCornerSize,
            ))
            .navigationBarsPadding(),
    ) {
        val hint = stringResource(if (hand.picked == null) Res.string.sticker_hint else Res.string.sticker_picked_hint)
        val close = @Composable { IconButton(onClose) { Icon(Icons.Close, stringResource(Res.string.close)) } }
        val row = @Composable { modifier: Modifier, size: Dp ->
            LazyRow(
                modifier = modifier,
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(stickers, key = { it }) { image -> TraySticker(image, themes, hand, size, onDrop) }
            }
        }
        // A short window needs its height for the dates, so there the tray is a single row.
        val short = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
        if (short) {
            Row(Modifier.padding(vertical = 4.dp).semantics { contentDescription = hint }, verticalAlignment = Alignment.CenterVertically) {
                row(Modifier.weight(1f), 52.dp)
                close()
            }
        } else {
            Row(Modifier.padding(start = 20.dp, end = 6.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    hint,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                close()
            }
            row(Modifier.padding(bottom = 12.dp), 76.dp)
        }
    }
}

@Composable
private fun TraySticker(image: String, themes: ThemeLibrary, hand: StickerHand, size: Dp, onDrop: (String, Offset) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val drop by rememberUpdatedState(onDrop)
    var origin by remember { mutableStateOf(Offset.Zero) }
    val picked = hand.picked == image
    val inHand = hand.dragged == image
    fun toggle() {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        hand.picked = if (hand.picked == image) null else image
    }
    StickerImage(
        image,
        themes,
        Modifier.size(size)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(image) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    hand.picked = null
                    hand.dragged = image
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            // A quick release can be further along than the last move, so it counts too.
                            hand.position = origin + change.position
                            if (!change.pressed) {
                                drop(image, hand.position)
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        hand.dragged = null
                    }
                }
            }
            .pointerInput(image) { detectTapGestures { toggle() } }
            .semantics {
                contentDescription = stickerName(image)
                onClick { toggle(); true }
            }
            .graphicsLayer {
                alpha = if (inHand) 0.25f else 1f
                scaleX = if (picked) 1.14f else 0.94f
                scaleY = scaleX
                rotationZ = if (picked) -8f else 0f
            },
    )
}

@Composable
fun StickerInHand(hand: StickerHand, themes: ThemeLibrary) {
    val image = hand.dragged ?: return
    val half = with(LocalDensity.current) { 48.dp.toPx() }
    Box(
        Modifier.offset { IntOffset((hand.position.x - half).roundToInt(), (hand.position.y - half).roundToInt()) }
            .graphicsLayer { rotationZ = -6f },
    ) { StickerImage(image, themes, Modifier.size(96.dp)) }
}

@Composable
fun StickerImage(image: String, themes: ThemeLibrary, modifier: Modifier = Modifier) {
    val bitmap by themes.rememberImage(image, StickerPixels)
    Box(modifier) { bitmap?.let { Image(it, contentDescription = null, Modifier.matchParentSize()) } }
}

fun stickerName(image: String): String = image.substringAfterLast('/').substringBeforeLast('.')
