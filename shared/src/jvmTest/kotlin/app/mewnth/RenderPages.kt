package app.mewnth

import androidx.compose.ui.use
import app.mewnth.data.PlacedSticker
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Repeat
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.Sheet
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.Locale
import kotlin.test.Test

/** Renders the real screens to build/renders for a person to look at. Set MEWNTH_RENDER=1, or to theme ids. */
class RenderPages {
    private val out = File("build/renders").apply { mkdirs() }
    private val asked = System.getenv("MEWNTH_RENDER")?.split(',')

    @Test
    fun pages() {
        val only = (asked ?: return) - "1"
        for (theme in listOf("doodle", "meadow", "peekaboo", "riso", "pantry").filter { only.isEmpty() || it in only }) {
            for (month in 1..11) shot("$theme-%02d".format(month), theme, YearMonth(2027, month))
            shot("$theme-12", theme, YearMonth(2026, 12), Locale.US)
            for (step in listOf(0.12f, 0.35f, 0.65f)) shot("$theme-turn-$step", theme, YearMonth(2027, 1), turn = step)
            for (screen in Screen.All - Screen.Phone) {
                shot("$theme-${screen.name}", theme, YearMonth(2027, 5), screen = screen)
                shot("$theme-${screen.name}-12", theme, YearMonth(2026, 12), Locale.US, screen = screen)
            }
        }
    }

    @Test
    fun sheets() {
        if (asked == null) return
        val january = YearMonth(2027, 1)
        shot("day", "doodle", january) { it.openDay(LocalDate(2027, 1, 14)) }
        shot("year", "doodle", january) { it.openYear() }
        shot("sheet-months", "doodle", january) { it.sheet = Sheet.Months }
        shot("sheet-stickers", "doodle", january) { it.sheet = Sheet.Stickers(LocalDate(2027, 1, 20)) }
        shot("sheet-editor", "peekaboo", january) { it.sheet = Sheet.Editor(LocalDate(2027, 1, 14)) }
        shot("sheet-themes", "riso", january) { it.sheet = Sheet.Themes }
        for (screen in Screen.All.filter { it.name in listOf("landscape", "narrow") }) {
            shot("sheet-themes-${screen.name}", "riso", january, screen = screen) { it.sheet = Sheet.Themes }
            shot("day-${screen.name}", "doodle", january, screen = screen) { it.openDay(LocalDate(2027, 1, 14)) }
            shot("year-${screen.name}", "doodle", january, screen = screen) { it.openYear() }
        }
        shot("sheet-settings", "meadow", january) { it.sheet = Sheet.Settings }
        for (theme in listOf("doodle", "meadow", "peekaboo", "riso", "pantry")) {
            shot("tray-$theme", theme, YearMonth(2027, 5)) { it.openStickerTray() }
            shot("tray-split-$theme", theme, YearMonth(2027, 5), screen = Screen.All.first { it.name == "split" }) { it.openStickerTray() }
        }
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
        screen: Screen = Screen.Phone,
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
        val state = CalendarState(app, fixedClock(LocalDate(month.year, month.month, 15)))
        prepare(state)
        screen.scene { App(state) }.use { scene ->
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
