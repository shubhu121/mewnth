package app.mewnth.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.data.ThemeLibrary
import app.mewnth.data.rememberImage
import app.mewnth.model.index
import app.mewnth.model.monthFromIndex
import app.mewnth.render.MonthLayout
import app.mewnth.render.MonthScene
import app.mewnth.render.PageGeometry
import app.mewnth.render.TypeCase
import app.mewnth.render.imageFit
import app.mewnth.render.layoutFor
import app.mewnth.render.PageRoom
import app.mewnth.theme.LayoutKind
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/** Which month is on top. Positions count months from the one the app opened on, which keeps floats precise. */
@Stable
class DeckState(initial: YearMonth) {
    private val origin = initial.index
    val position = Animatable(0f)

    /** The page the visible window is built around. It moves only when a turn has finished. */
    var anchor by mutableIntStateOf(0)
        private set

    val month: YearMonth get() = monthAt(anchor)
    val isMoving: Boolean get() = position.isRunning || position.value != anchor.toFloat()

    fun monthAt(page: Int): YearMonth = monthFromIndex(origin + page)

    fun pageOf(month: YearMonth): Int = month.index - origin

    suspend fun drag(to: Float) = position.snapTo(to)

    suspend fun settle(page: Int, velocity: Float = 0f) {
        if (abs(page - anchor) > 1) anchor = page - (page - anchor).sign
        position.animateTo(
            page.toFloat(),
            spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMediumLow / 1.6f, visibilityThreshold = 0.0015f),
            velocity,
        )
        anchor = page
    }

    /** A month to turn to, set from outside the screen. The deck turns once it is on screen and has frames to draw. */
    private var requested by mutableStateOf<Request?>(null)

    private class Request(val month: YearMonth)

    fun request(month: YearMonth) {
        requested = Request(month)
    }

    /** A finger on the page interrupts a turn. That request is over then, but a newer one still counts. */
    internal suspend fun followRequests() = snapshotFlow { requested }.filterNotNull().collectLatest { request ->
        try {
            turnTo(request.month)
        } finally {
            if (requested === request) requested = null
        }
    }

    /** Turns to a month, riffling through at most the last two pages on the way. */
    private suspend fun turnTo(month: YearMonth) {
        val page = pageOf(month)
        val distance = page - position.value
        if (abs(distance) > 2) {
            val near = page - 2 * distance.sign.toInt()
            anchor = near
            position.snapTo(near.toFloat())
        }
        settle(page)
    }
}

/** A pile of month pages, each as large as the screen, that can be turned, tapped, and stuck on. */
@Composable
fun MonthDeck(
    state: DeckState,
    pack: ThemePack,
    themes: ThemeLibrary,
    sceneFor: @Composable (YearMonth) -> MonthScene,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    margins: PaddingValues = PaddingValues(),
    hitTester: DayHitTester? = null,
    onPictureShown: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val layout = layoutFor(pack.layout)
    val motion = motionFor(pack.layout)
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val type = rememberTypeCase(themes, pack)

    LaunchedEffect(state) { state.followRequests() }
    LaunchedEffect(state, motion) {
        var last = 0
        snapshotFlow { floor(state.position.value * motion.hapticSteps + 0.5f).toInt() }.drop(1).collect {
            if (it != last) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            last = it
        }
    }

    BoxWithConstraints(modifier) {
        val desk = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val clear = with(density) {
            Rect(
                margins.calculateLeftPadding(direction).toPx(),
                margins.calculateTopPadding().toPx(),
                desk.width - margins.calculateRightPadding(direction).toPx(),
                desk.height - margins.calculateBottomPadding().toPx(),
            )
        }
        // While a window is being resized it can be too small to hold a page at all.
        if (clear.width < 1f || clear.height < 1f) return@BoxWithConstraints
        val buttons = WindowInsets.tappableElement
        val room = PageRoom(
            page = desk,
            clear = clear,
            sideBySide = PageRoom.splits(desk, with(density) { LeastToolbarWidth.toPx() }),
            buttonsLeft = buttons.getLeft(density, direction).toFloat(),
            buttonsBottom = buttons.getBottom(density).toFloat(),
        )

        // Only seen while a page is off the pile, and above the card of a stand.
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val under = floor(state.position.value).toInt()
                val wall = { page: Int -> pack.style(state.monthAt(page)).backdrop }
                drawRect(lerp(wall(under), wall(under + 1), state.position.value - under))
            },
        )

        val currentClick by rememberUpdatedState(onDayClick)
        // The page being read comes first: it opens the app alone, and its art is the first to load.
        var ready by remember { mutableIntStateOf(1) }
        LaunchedEffect(Unit) {
            while (ready < PageOffsets.size) {
                withFrameNanos { }
                ready++
            }
        }
        val pages = PageOffsets.take(ready).map { state.anchor + it }.map { page ->
            key(page) {
                val scene = sceneFor(state.monthAt(page))
                val geometry = remember(layout, room, scene.grid.rows, scene.monthNumber, rightToLeft, scene.art) {
                    layout.geometry(room, scene.grid.rows, scene.monthNumber, rightToLeft, scene.art)
                }
                PageOnDeck(page, scene, geometry)
            }
        }
        val currentPage by rememberUpdatedState(pages.first())
        LaunchedEffect(Unit) {
            themes.image("${pack.id}/${currentPage.scene.style.art}", currentPage.geometry.art.width.roundToInt())
            withFrameNanos { }
            onPictureShown()
        }
        fun dayAt(point: Offset): LocalDate? =
            currentPage.run { geometry.grid.dateAt(scene.grid, point) }

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coordinates ->
                    hitTester?.dayAt = { root -> dayAt(root - coordinates.positionInRoot()) }
                }
                .pointerInput(motion, desk, rightToLeft) {
                    turnPages(state, scope, motion, desk, rightToLeft)
                }
                .pointerInput(pack.id) {
                    detectTapGestures { point -> if (!state.isMoving) dayAt(point)?.let(currentClick) }
                },
            content = {
                for (page in pages) key(page.number) {
                    DeckPage(state, page, layout, motion, type, pack, themes)
                }
            },
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(Constraints()) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeables.forEachIndexed { index, placeable ->
                    placeable.place(0, 0, zIndex = -pages[index].number.toFloat())
                }
            }
        }

        val settledPage by produceState<Int?>(null, state.anchor) {
            value = null
            delay(350)
            value = state.anchor
        }
        if (settledPage == state.anchor) {
            DaySemantics(currentPage.scene, currentPage.geometry, currentClick) { step ->
                scope.launch { state.settle(state.anchor + step) }
            }
        }
    }
}

private val PageOffsets = listOf(0, 1, -1, 2, -2)

private data class PageOnDeck(val number: Int, val scene: MonthScene, val geometry: PageGeometry)

/** Lets something dragged over the whole screen, like a sticker, find the date under it. */
class DayHitTester {
    var dayAt: (Offset) -> LocalDate? = { null }
}

@Composable
fun rememberTypeCase(themes: ThemeLibrary, pack: ThemePack): TypeCase {
    val resolver = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    return remember(pack.id, resolver, density.density, direction) {
        themes.typeCase(pack, resolver, density, direction)
    }
}

@Composable
private fun DeckPage(
    state: DeckState,
    onDeck: PageOnDeck,
    layout: MonthLayout,
    motion: PageMotion,
    type: TypeCase,
    pack: ThemePack,
    themes: ThemeLibrary,
) {
    val (page, scene, geometry) = onDeck
    val visible by remember(state, motion) { derivedStateOf { motion.isVisible(page - state.position.value) } }
    val showsBack by remember(state, motion) { derivedStateOf { motion.showsBack(page - state.position.value) } }
    val sheet = remember(geometry.paper) { SheetShape(geometry.paper) }
    Box(
        Modifier.sizePx(geometry.page).graphicsLayer {
            val offset = page - state.position.value
            alpha = if (visible) 1f else 0f
            if (offset < 0f) {
                val loose = (-offset * 8).coerceAtMost(1f)
                shape = sheet.withCorners(if (pack.layout == LayoutKind.Split) 0f else geometry.page.width * 0.05f * loose)
                clip = pack.layout == LayoutKind.Card || pack.layout == LayoutKind.Postcard || pack.layout == LayoutKind.Strip
                shadowElevation = 18f * density * loose
                with(motion) { leave(-offset, geometry.page) }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (showsBack) 0f else 1f }) {
            PageFace(scene, geometry, layout, type, pack, themes) { motion.artRise(page - state.position.value) }
        }
        scene.style.back?.let { back ->
            val image by themes.rememberImage("${pack.id}/$back", (geometry.page.width * 0.8f).roundToInt())
            Spacer(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        alpha = if (showsBack) 1f else 0f
                        rotationY = 180f
                    }
                    .drawBehind {
                        drawRect(scene.style.paper)
                        image?.let { imageFit(it, Rect(center, this.size.width * 0.48f)) }
                    },
            )
        }
    }
}

/** One printed page, used by the deck and by the theme previews. */
@Composable
fun PageFace(
    scene: MonthScene,
    geometry: PageGeometry,
    layout: MonthLayout,
    type: TypeCase,
    pack: ThemePack,
    themes: ThemeLibrary,
    artRise: () -> Float = { 1f },
) {
    val art by themes.rememberImage("${pack.id}/${scene.style.art}", geometry.art.width.roundToInt())
    Spacer(
        Modifier.fillMaxSize().graphicsLayer().drawWithCache {
            onDrawBehind { with(layout) { paintPaper(scene, geometry, type) } }
        },
    )
    Spacer(
        Modifier.fillMaxSize()
            .graphicsLayer {
                clip = artRise() < 1f
                shape = AboveEdge(geometry.paper.top)
            }
            .graphicsLayer { translationY = (1f - artRise()) * geometry.art.height * 0.9f }
            .drawBehind { art?.let { with(layout) { paintArt(scene, geometry, it) } } },
    )
    Spacer(Modifier.fillMaxSize().drawBehind { with(layout) { paintOverArt(scene, geometry) } })
}

/** The outline of the paper on a page, for its shadow and its corners. */
private class SheetShape(private val paper: Rect, private val corner: Float = 0f) : Shape {
    fun withCorners(radius: Float) = if (radius == corner) this else SheetShape(paper, radius)

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        if (corner == 0f) Outline.Rectangle(paper) else Outline.Rounded(RoundRect(paper, CornerRadius(corner)))
}

@Composable
private fun DaySemantics(
    scene: MonthScene,
    geometry: PageGeometry,
    onDayClick: (LocalDate) -> Unit,
    onTurn: (Int) -> Unit,
) {
    val words = pageWords()
    for (day in 1..scene.grid.dayCount) {
        val date = LocalDate(scene.grid.month.year, scene.grid.month.month, day)
        val rect = geometry.grid.dayRect(scene.grid, date)
        Spacer(
            Modifier.placePx(rect).semantics {
                contentDescription = words.day(scene.locale.longDate(date), scene.marks[date] ?: 0, date == scene.today)
                onClick {
                    onDayClick(date)
                    true
                }
                customActions = listOf(
                    CustomAccessibilityAction(words.nextMonth) { onTurn(1); true },
                    CustomAccessibilityAction(words.previousMonth) { onTurn(-1); true },
                )
            },
        )
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.turnPages(
    state: DeckState,
    scope: CoroutineScope,
    motion: PageMotion,
    desk: Size,
    rightToLeft: Boolean,
) = coroutineScope {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
        var travelled = Offset.Zero
        var vertical = false
        var started: PointerInputChange? = null
        while (started == null) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!change.pressed || change.isConsumed) return@awaitEachGesture
            travelled += change.positionChange()
            velocity.addPosition(change.uptimeMillis, change.position)
            if (travelled.getDistance() > viewConfiguration.touchSlop) {
                vertical = abs(travelled.y) > abs(travelled.x)
                if (vertical && motion.verticalSwipe == VerticalSwipe.None) return@awaitEachGesture
                change.consume()
                started = change
            }
        }
        fun pages(distance: Offset): Float = when {
            vertical && motion.verticalSwipe == VerticalSwipe.DownIsNext -> distance.y / (desk.height * 0.55f)
            vertical -> -distance.y / (desk.height * 0.55f)
            rightToLeft -> distance.x / (desk.width * 0.8f)
            else -> -distance.x / (desk.width * 0.8f)
        }
        val from = state.position.value
        val home = from.roundToInt()
        var moved = Offset.Zero
        fun target() = (from + pages(moved)).coerceIn(home - 1f, home + 1f)
        val finished = drag(started.id) { change ->
            moved += change.positionChange()
            velocity.addPosition(change.uptimeMillis, change.position)
            change.consume()
            val to = target()
            scope.launch { state.drag(to) }
        }
        val speed = if (finished) velocity.calculateVelocity().let { pages(Offset(it.x, it.y)) } else 0f
        val projected = target() + speed * 0.18f
        val page = projected.roundToInt().coerceIn(home - 1, home + 1)
        scope.launch { state.settle(page, speed.coerceIn(-9f, 9f)) }
    }
}
