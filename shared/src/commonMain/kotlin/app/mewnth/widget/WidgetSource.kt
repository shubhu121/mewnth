package app.mewnth.widget

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.mewnth.Mewnth
import app.mewnth.model.MonthGrid
import app.mewnth.model.Occurrence
import app.mewnth.model.yearMonth
import app.mewnth.render.MonthScene
import app.mewnth.render.StickerOnDate
import app.mewnth.resources.Res
import app.mewnth.resources.all_day
import app.mewnth.resources.day_empty
import app.mewnth.resources.tomorrow
import app.mewnth.ui.countsIn
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.getString

/** Gathers what the widgets show on [today]. A null theme follows the app's. */
class WidgetSource(private val app: Mewnth) {
    suspend fun content(themeId: String?, today: LocalDate, rightToLeft: Boolean): WidgetContent {
        val month = today.yearMonth
        val pack = pack(themeId)
        val occurrences = app.occurrences(month.firstDay, maxOf(month.lastDay, today.plus(DaysAhead, DateTimeUnit.DAY)))
        val stickers = app.events.awaitLoaded().stickers.values.filter { it.date.yearMonth == month }
        return WidgetContent(
            scene = MonthScene(
                grid = MonthGrid(month, app.weekStart),
                layout = pack.layout,
                style = pack.style(month),
                locale = app.platform.locale(),
                today = today,
                rightToLeft = rightToLeft,
                marks = occurrences.filter { it.startDate <= month.lastDay }.countsIn(month),
                stickers = stickers.associate {
                    it.date to StickerOnDate(app.themes.decode(it.image, StickerWidth, drawable = false), it.tilt)
                },
            ),
            today = today,
            upcoming = occurrences.filter { it.lastOccupiedDate >= today }.sortedWith(Occurrence.dayOrder).take(MaxUpcoming),
            tomorrow = getString(Res.string.tomorrow),
            allDay = getString(Res.string.all_day),
            nothing = getString(Res.string.day_empty),
        )
    }

    fun painter(
        content: WidgetContent,
        themeId: String?,
        artWidth: Int,
        resolver: FontFamily.Resolver,
        density: Density,
    ): WidgetPainter {
        val pack = pack(themeId)
        return WidgetPainter(
            content = content,
            art = app.themes.decode("${pack.id}/${content.scene.style.art}", artWidth, drawable = false),
            type = app.themes.typeCase(pack, resolver, density, LayoutDirection.Ltr),
            density = density,
        )
    }

    private fun pack(themeId: String?) = app.themes.pack(themeId ?: app.settings.state.value.themeId)

    private companion object {
        const val DaysAhead = 60
        const val MaxUpcoming = 6
        const val StickerWidth = 160
    }
}
