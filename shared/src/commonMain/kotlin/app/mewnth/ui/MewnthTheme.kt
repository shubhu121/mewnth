package app.mewnth.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mewnth.render.TypeCase
import app.mewnth.theme.MonthStyle

private val Night = Color(0xFF17131F)

/** Dresses the sheets in the paper and inks of the month on the desk. */
@Composable
fun MewnthTheme(style: MonthStyle, type: TypeCase, dark: Boolean, content: @Composable () -> Unit) {
    val colors = remember(style, dark) {
        val surface = if (dark) lerp(style.backdrop, Night, 0.86f) else lerp(style.backdrop, Color(0xFFFFFDF8), 0.62f)
        val raised = if (dark) lerp(surface, Color.White, 0.08f) else lerp(surface, Color.White, 0.55f)
        val inks = listOf(style.ink, style.accent, style.todayFill, style.paper)
        val ink = inks.firstOrNull { contrast(it, surface) >= 7f } ?: if (dark) Color(0xFFFFF8EE) else Color(0xFF231C2B)
        val primary = listOf(style.todayFill, style.accent, style.paper, style.weekend)
            .firstOrNull { contrast(it, surface) >= 3f && it != ink } ?: ink
        val onPrimary = if (contrast(Color.White, primary) >= 3f) Color.White else Color(0xFF231C2B)
        val base = if (dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = lerp(surface, primary, 0.18f),
            onPrimaryContainer = ink,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = lerp(surface, primary, 0.20f),
            onSecondaryContainer = ink,
            tertiary = primary,
            tertiaryContainer = lerp(surface, primary, 0.14f),
            onTertiaryContainer = ink,
            background = surface,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            onSurfaceVariant = lerp(ink, surface, 0.28f),
            surfaceVariant = raised,
            surfaceContainerLowest = raised,
            surfaceContainerLow = surface,
            surfaceContainer = raised,
            surfaceContainerHigh = raised,
            surfaceContainerHighest = lerp(raised, ink, 0.08f),
            surfaceTint = Color.Transparent,
            outline = lerp(ink, surface, 0.5f),
            outlineVariant = lerp(ink, surface, 0.82f),
        )
    }
    val typography = remember(type) { typography(type.title, type.grid) }
    MaterialTheme(colors, MewnthShapes, typography, content)
}

private val MewnthShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

private fun typography(title: FontFamily, text: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.dressed(font: FontFamily, scale: Float = 1f) =
        copy(fontFamily = font, fontSize = fontSize * scale, letterSpacing = 0.sp)
    return Typography(
        displayLarge = base.displayLarge.dressed(title),
        displayMedium = base.displayMedium.dressed(title),
        displaySmall = base.displaySmall.dressed(title),
        headlineLarge = base.headlineLarge.dressed(title),
        headlineMedium = base.headlineMedium.dressed(title),
        headlineSmall = base.headlineSmall.dressed(title),
        titleLarge = base.titleLarge.dressed(title, 1.1f),
        titleMedium = base.titleMedium.dressed(text, 1.08f),
        titleSmall = base.titleSmall.dressed(text),
        bodyLarge = base.bodyLarge.dressed(text, 1.06f),
        bodyMedium = base.bodyMedium.dressed(text, 1.06f),
        bodySmall = base.bodySmall.dressed(text, 1.06f),
        labelLarge = base.labelLarge.dressed(text, 1.1f),
        labelMedium = base.labelMedium.dressed(text, 1.06f),
        labelSmall = base.labelSmall.dressed(text, 1.06f),
    )
}

fun contrast(a: Color, b: Color): Float {
    val light = maxOf(a.luminance(), b.luminance())
    val dark = minOf(a.luminance(), b.luminance())
    return (light + 0.05f) / (dark + 0.05f)
}
