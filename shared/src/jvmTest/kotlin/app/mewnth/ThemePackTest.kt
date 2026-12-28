package app.mewnth

import app.mewnth.theme.FontCoverage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemePackTest {
    private val platform = TestPlatform()
    private val themes = Mewnth(platform).themes

    @Test
    fun everyFileAPackNamesIsBundled() {
        for (id in themes.ids) {
            val pack = themes.pack(id)
            assertEquals(id, pack.id)
            val files = pack.months.flatMap { listOfNotNull(it.art, it.back, it.titleFont) } +
                pack.stickers + pack.fonts.title + pack.fonts.grid
            files.distinct().forEach { assertTrue(platform.readAsset("themes/$id/$it").isNotEmpty(), "$id/$it") }
        }
    }

    @Test
    fun fontCoverageIsReadFromTheFont() {
        val pack = themes.pack("pantry")
        val font = FontCoverage(platform.readAsset("themes/pantry/${pack.months[0].titleFont}"))
        assertTrue(font.hasAll("January 2027"))
        assertFalse(font.hasAll("जनवरी"))
        assertFalse(font.hasAll("1月"))
    }
}
