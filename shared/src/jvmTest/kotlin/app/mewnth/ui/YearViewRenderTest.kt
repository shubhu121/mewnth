package app.mewnth.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import app.mewnth.Screen
import app.mewnth.TestPlatform
import app.mewnth.data.ThemeLibrary
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.Locale
import kotlin.test.Test

class YearViewRenderTest {
    @Test
    fun renderYears() {
        if (System.getenv("MEWNTH_RENDER_YEAR") != "1") return
        val phone = Screen("phone", 1080, 2340, 2.625f)
        for (theme in ThemeLibrary(TestPlatform()).ids) shot(theme, phone)
        val today = LocalDate(2026, 12, 28)
        shot("doodle", phone, Locale.US, focus = today, today = today)
        for (screen in Screen.All.filter { it.name in setOf("narrow", "large-text", "split", "landscape", "tablet") }) {
            shot("doodle", screen, Locale.US)
        }
        shot("peekaboo", Screen.Phone, Locale.forLanguageTag("ar-EG"), LayoutDirection.Rtl)
        shot("pantry", Screen.Phone, Locale.forLanguageTag("hi-IN"))
    }

    private fun shot(
        theme: String,
        screen: Screen,
        language: Locale = Locale.UK,
        direction: LayoutDirection = LayoutDirection.Ltr,
        focus: LocalDate = LocalDate(2028, 2, 29),
        today: LocalDate = LocalDate(2028, 12, 24),
    ) {
        val platform = TestPlatform(language)
        val locale = platform.locale()
        val themes = ThemeLibrary(platform)
        val pack = themes.pack(theme)
        val out = File("build/renders/year").apply { mkdirs() }
        screen.scene {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                YearView(focus, today, pack, themes, locale, locale.firstDayOfWeek, {}, {})
            }
        }.use { scene ->
            repeat(5) {
                scene.render(it * 80_000_000L)
                Thread.sleep(25)
            }
            val image = scene.render(500_000_000L)
            val path = "$theme-${screen.name}-${language.toLanguageTag()}.png"
            File(out, path).writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
        }
    }
}
