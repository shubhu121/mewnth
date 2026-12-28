package app.mewnth

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.mewnth.data.PlacedSticker
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Repeat
import app.mewnth.widget.WidgetKind
import app.mewnth.widget.WidgetSource
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.util.Locale
import kotlin.test.Test

/** Draws every widget in every theme to build/widgets. Set MEWNTH_RENDER=1 to run it. */
class RenderWidgets {
    @Test
    fun widgets() = runBlocking {
        if (System.getenv("MEWNTH_RENDER") == null) return@runBlocking
        Locale.setDefault(Locale.UK)
        ImageComposeScene(1, 1) { }.use { it.render() } // Starting a scene registers the desktop text engine.
        val out = File("build/widgets").apply { mkdirs() }
        val app = Mewnth(TestPlatform())
        val today = LocalDate(2027, 1, 15)
        fun event(title: String, day: Int, minute: Int?, repeat: Repeat = Repeat.None) = LocalDate(2027, 1, day).let {
            CalendarEvent(0, title, "", it, minute, it, minute?.plus(60), repeat, null, null)
        }
        app.events.save(event("Lunch with Mia", 15, 13 * 60))
        app.events.save(event("Pottery class", 6, 18 * 60, Repeat.Weekly))
        app.events.save(event("Vet, bring the big carrier", 16, 9 * 60 + 30))
        app.events.save(event("Dad's birthday", 23, null, Repeat.Yearly))
        app.events.placeSticker(PlacedSticker(LocalDate(2027, 1, 20), "doodle/stickers/bloom.webp", 8f))
        val source = WidgetSource(app)
        val sizes = mapOf(WidgetKind.Today to Size(170f, 180f), WidgetKind.Upcoming to Size(360f, 180f), WidgetKind.Month to Size(360f, 390f))
        for (theme in app.themes.ids) {
            val content = source.content(theme, today, rightToLeft = false)
            val painter = source.painter(content, theme, 800, createFontFamilyResolver(), Density(2f))
            for ((kind, size) in sizes) {
                val image = Image.makeFromBitmap(painter.paint(kind, size * 2f).asSkiaBitmap())
                File(out, "$theme-$kind.png").writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
            }
        }
    }
}
