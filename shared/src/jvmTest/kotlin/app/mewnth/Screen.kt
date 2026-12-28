package app.mewnth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** A phone screen to lay the app out on. Bars are in dp. */
class Screen(
    val name: String,
    val width: Int,
    val height: Int,
    val density: Float,
    private val statusBar: Int = 32,
    private val navigationBar: Int = 24,
    private val fontScale: Float = 1f,
    private val buttonsLeft: Int = 0,
    private val buttonsRight: Int = 0,
    private val buttonsBottom: Int = 0,
) {
    fun scene(content: @Composable () -> Unit) = ImageComposeScene(width, height, Density(density, fontScale)) { Bars(content) }

    /** For the test runner, which has a density of its own. */
    @Composable
    fun Frame(direction: LayoutDirection = LayoutDirection.Ltr, content: @Composable () -> Unit) = CompositionLocalProvider(
        LocalDensity provides Density(density, fontScale),
        LocalLayoutDirection provides direction,
    ) { Bars(content) }

    @OptIn(InternalComposeUiApi::class)
    @Composable
    private fun Bars(content: @Composable () -> Unit) {
        val insets = object : PlatformWindowInsets {
            override val statusBars = PlatformInsets(0, (statusBar * density).toInt(), 0, 0)
            override val navigationBars = PlatformInsets((buttonsLeft * density).toInt(), 0, (buttonsRight * density).toInt(), (navigationBar * density).toInt())
            override val systemBars = PlatformInsets((buttonsLeft * density).toInt(), (statusBar * density).toInt(), (buttonsRight * density).toInt(), (navigationBar * density).toInt())
            override val tappableElement = PlatformInsets((buttonsLeft * density).toInt(), (statusBar * density).toInt(), (buttonsRight * density).toInt(), (buttonsBottom * density).toInt())
        }
        CompositionLocalProvider(LocalPlatformWindowInsets provides insets, content = content)
    }

    companion object {
        /** shubhu's phone: 1080 by 2340, gesture navigation. */
        val Phone = Screen("phone", 720, 1560, 1.75f)
        val All = listOf(
            Phone,
            Screen("tall", 720, 1680, 1.75f),
            Screen("short", 720, 1280, 2f, statusBar = 24, navigationBar = 48),
            Screen("narrow", 640, 1136, 2f, statusBar = 24, navigationBar = 48),
            Screen("large-text", 720, 1560, 1.75f, fontScale = 1.6f),
            Screen("split", 640, 720, 2f, statusBar = 24, navigationBar = 48, fontScale = 1.6f),
            Screen("squat", 860, 800, 2f, statusBar = 24),
            Screen("landscape", 1560, 720, 1.75f, statusBar = 24),
            Screen("tablet", 1200, 1600, 1.5f, statusBar = 24),
        )
    }
}
