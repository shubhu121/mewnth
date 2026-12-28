package app.mewnth

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.mewnth.data.PlacedSticker
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Repeat
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.Sheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.time.Clock

/** Renders the real screens to build/renders for a person to look at. Set MEWNTH_RENDER=1, or to theme ids. */
class RenderPages {
    private val out = File("build/renders").apply { mkdirs() }
    private val asked = System.getenv("MEWNTH_RENDER")?.split(',')

    @Test
    fun pages() {
        val only = (asked ?: return) - "1"
        for (theme in listOf("doodle", "meadow", "peekaboo", "riso", "pantry").filter { only.isEmpty() || it in only }) {
            for (month in listOf(1, 3, 5, 8, 10, 11)) shot("$theme-%02d".format(month), theme, YearMonth(2027, month))
            for (step in listOf(0.3f, 0.6f)) shot("$theme-turn-$step", theme, YearMonth(2027, 1), turn = step)
        }
    }

    @Test
    fun sheets() {
        if (asked == null) return
        val january = YearMonth(2027, 1)
        shot("sheet-day", "doodle", january) { it.sheet = Sheet.Day(LocalDate(2027, 1, 14)) }
        shot("sheet-editor", "peekaboo", january) { it.sheet = Sheet.Editor(LocalDate(2027, 1, 14)) }
        shot("sheet-themes", "riso", january) { it.sheet = Sheet.Themes }
        shot("sheet-settings", "meadow", january) { it.sheet = Sheet.Settings }
        shot("stickers", "doodle", january) { it.stickerTrayOpen = true }
        shot("japanese", "peekaboo", january, Locale.JAPAN)
        shot("hindi", "pantry", january, Locale.forLanguageTag("hi-IN"))
        shot("german", "pantry", YearMonth(2027, 9), Locale.GERMANY)
    }

    private fun shot(
        name: String,
        theme: String,
        month: YearMonth,
        locale: Locale = Locale.UK,
        turn: Float = 0f,
        prepare: (CalendarState) -> Unit = {},
    ) {
        Locale.setDefault(locale)
        val app = Mewnth(TestPlatform(locale))
        app.settings.setTheme(theme)
        runBlocking {
            app.events.save(event("Dentist", LocalDate(month.year, month.month, 14), 9 * 60 + 30))
            app.events.save(event("Lunch with Mia", LocalDate(month.year, month.month, 14), 13 * 60))
            app.events.save(event("Pottery class", LocalDate(month.year, month.month, 6), 18 * 60, Repeat.Weekly))
            val sticker = app.themes.pack(theme).stickers.firstOrNull()?.let { "$theme/$it" } ?: "doodle/stickers/bloom.webp"
            app.events.placeSticker(PlacedSticker(LocalDate(month.year, month.month, 20), sticker, 8f))
        }
        val noon = LocalDate(month.year, month.month, 15).atTime(12, 0).toInstant(TimeZoneContext.System.currentTimeZone())
        val clock = object : Clock {
            override fun now() = noon
        }
        val state = CalendarState(app, CoroutineScope(Dispatchers.Unconfined), clock)
        prepare(state)
        ImageComposeScene(720, 1600, Density(1.75f)) { App(state) }.use { scene ->
            scene.render(0)
            runBlocking { state.deck.drag(turn) }
            var time = 0L
            repeat(8) {
                time += 150_000_000
                scene.render(time)
                Thread.sleep(25)
            }
            val image = scene.render(time + 50_000_000)
            File(out, "$name.png").writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
        }
    }

    private fun event(title: String, date: LocalDate, minute: Int, repeat: Repeat = Repeat.None) =
        CalendarEvent(0, title, "", date, minute, date, minute + 60, repeat, null, null)
}
