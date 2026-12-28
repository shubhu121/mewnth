package app.mewnth.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import app.mewnth.platform.Platform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.render.TypeCase
import app.mewnth.theme.ArtFacts
import app.mewnth.theme.FontCoverage
import app.mewnth.theme.MonthStyle
import app.mewnth.theme.ThemePack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.YearMonth
import kotlinx.datetime.number
import kotlinx.serialization.json.Json

/** Loads the bundled theme packs. Art is decoded off the main thread and kept in a small cache. */
class ThemeLibrary(private val platform: Platform) {
    private val json = Json { ignoreUnknownKeys = true }
    private val packs = MutableStateFlow(emptyMap<String, ThemePack>())
    private val facts = MutableStateFlow(emptyMap<String, List<ArtFacts>>())
    private val fonts = MutableStateFlow(emptyMap<String, FontFamily>())
    private val coverage = MutableStateFlow(emptyMap<String, FontCoverage>())
    private val images = ImageCache(MaxCachedPixels)
    private val decoding = Semaphore(2)

    val ids: List<String> = listOf("doodle", "meadow", "peekaboo", "riso", "pantry")

    fun pack(id: String): ThemePack {
        val known = if (id in ids) id else DefaultTheme
        return packs.remember(known) {
            json.decodeFromString(platform.readAsset("themes/$known/theme.json").decodeToString())
        }
    }

    fun artFacts(pack: ThemePack, month: YearMonth): ArtFacts = facts.remember(pack.id) {
        json.decodeFromString<List<ArtFacts>>(platform.readAsset("art/${pack.id}.json").decodeToString())
    }[month.month.number - 1]

    fun font(pack: ThemePack, file: String): FontFamily =
        fonts.remember("${pack.id}/$file") { platform.fontFamily("themes/${pack.id}/$file") }

    /** The month's own title font, unless it lacks a character of [title]. */
    private fun titleFont(pack: ThemePack, style: MonthStyle, title: String): FontFamily {
        val file = style.titleFont ?: return font(pack, pack.fonts.title)
        val covers = coverage.remember("${pack.id}/$file") { FontCoverage(platform.readAsset("themes/${pack.id}/$file")) }
        return font(pack, if (covers.hasAll(title)) file else pack.fonts.title)
    }

    fun typeCase(
        pack: ThemePack,
        resolver: FontFamily.Resolver,
        density: Density,
        direction: LayoutDirection,
    ): TypeCase = TypeCase(
        resolver, density, direction,
        title = font(pack, pack.fonts.title),
        grid = font(pack, pack.fonts.grid),
        monthTitle = { style, title -> titleFont(pack, style, title) },
    )

    fun cachedImage(path: String, width: Int): ImageBitmap? = images[ImageKey(path, bucket(width))]

    suspend fun image(path: String, width: Int): ImageBitmap {
        val key = ImageKey(path, bucket(width))
        images[key]?.let { return it }
        return withContext(Dispatchers.Default) {
            decoding.withPermit {
                images[key] ?: decode(path, key.width, drawable = true).also { images[key] = it }
            }
        }
    }

    fun decode(path: String, width: Int, drawable: Boolean): ImageBitmap =
        platform.decodeImage(platform.readAsset("themes/$path"), width, drawable)

    private fun bucket(width: Int): Int = ((width + 159) / 160 * 160).coerceIn(160, 1440)

    companion object {
        const val DefaultTheme = "doodle"
        private const val MaxCachedPixels = 24_000_000
    }
}

private inline fun <V : Any> MutableStateFlow<Map<String, V>>.remember(key: String, create: () -> V): V {
    value[key]?.let { return it }
    val created = create()
    update { if (key in it) it else it + (key to created) }
    return value.getValue(key)
}

private data class ImageKey(val path: String, val width: Int)

/** Least recently used images last out, bounded by pixels. Safe to use from any thread. */
private class ImageCache(private val maxPixels: Int) {
    private val entries = MutableStateFlow(emptyList<Pair<ImageKey, ImageBitmap>>())

    operator fun get(key: ImageKey): ImageBitmap? {
        val found = entries.value.firstOrNull { it.first == key } ?: return null
        if (entries.value.last() != found) entries.update { it - found + found }
        return found.second
    }

    operator fun set(key: ImageKey, image: ImageBitmap) = entries.update { current ->
        val kept = current.filter { it.first != key } + (key to image)
        var pixels = kept.sumOf { it.second.width * it.second.height }
        kept.dropWhile { (_, oldest) ->
            (pixels > maxPixels && oldest !== image).also { if (it) pixels -= oldest.width * oldest.height }
        }
    }
}

@Composable
fun ThemeLibrary.rememberImage(path: String?, width: Int): State<ImageBitmap?> =
    produceState(path?.let { cachedImage(it, width) }, path, width) {
        value = if (path == null || width <= 0) null else image(path, width)
    }
