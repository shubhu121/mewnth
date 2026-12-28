package app.mewnth

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.mewnth.data.PlacedSticker
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.Locale
import kotlin.test.Test

/** Swipes through months with real touch events and saves every frame of a 60 fps film. Set MEWNTH_FILM=1 to run it. */
class RenderTurns {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun film() {
        if (System.getenv("MEWNTH_FILM") == null) return
        Locale.setDefault(Locale.UK)
        for (theme in listOf("doodle", "meadow", "peekaboo", "riso", "pantry")) {
            val out = File("build/film/$theme").apply { deleteRecursively(); mkdirs() }
            val app = Mewnth(TestPlatform())
            app.settings.setTheme(theme)
            runBlocking {
                app.events.placeSticker(PlacedSticker(LocalDate(2027, 1, 20), app.themes.pack(theme).stickers.first().let { "$theme/$it" }, 8f))
            }
            val state = CalendarState(app, CoroutineScope(Dispatchers.Unconfined), fixedClock(LocalDate(2027, 1, 15)))
            ImageComposeScene(720, 1600, Density(1.75f)) { App(state) }.use { scene ->
                repeat(20) {
                    scene.render(it * 16_666_667L)
                    Thread.sleep(20)
                }
                var frame = 20
                var saved = 0
                fun touch(type: PointerEventType, x: Float) = scene.sendPointerEvent(
                    type, Offset(x, 800f), timeMillis = frame * 16_667L / 1000, type = PointerType.Touch,
                )
                fun next() {
                    val image = scene.render(frame++ * 16_666_667L)
                    val data = checkNotNull(image.encodeToData(EncodedImageFormat.JPEG, 92))
                    File(out, "%04d.jpg".format(saved++)).writeBytes(data.bytes)
                }
                repeat(18) { next() }
                repeat(3) {
                    touch(PointerEventType.Press, 600f)
                    for (step in 1..14) {
                        next()
                        touch(PointerEventType.Move, 600f - step * 30f)
                    }
                    touch(PointerEventType.Release, 180f)
                    repeat(52) { next() }
                }
            }
        }
    }
}
