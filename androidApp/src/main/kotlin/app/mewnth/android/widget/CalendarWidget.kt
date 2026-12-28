package app.mewnth.android.widget

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.state.PreferencesGlanceStateDefinition
import app.mewnth.android.MainActivity
import app.mewnth.android.mewnth
import app.mewnth.widget.WidgetContent
import app.mewnth.widget.WidgetKind
import app.mewnth.widget.WidgetPainter
import app.mewnth.widget.WidgetSource
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.math.sqrt
import kotlin.time.Clock

val WidgetThemeKey = stringPreferencesKey("theme")

/** Changes on every refresh, so a running widget session gathers its content again. */
val WidgetRevisionKey = longPreferencesKey("revision")

/**
 * One picture with invisible buttons over it. Glance has no custom fonts and Android 17 caps the bitmaps in an
 * update, so each size gets a single bitmap that is scaled to stay inside its share of that cap.
 */
abstract class CalendarWidget(private val kind: WidgetKind) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.mewnth
        val source = WidgetSource(app)
        val rightToLeft = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val sizes = sizeCount(context, id)
        val first = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        var gathered = gather(source, first, rightToLeft)
        provideContent {
            val state = currentState<Preferences>()
            val content by produceState(gathered, state[WidgetRevisionKey], state[WidgetThemeKey]) {
                if (gathered.key != keyOf(state)) gathered = gather(source, state, rightToLeft)
                value = gathered
            }
            Content(context, source, content, sizes)
        }
    }

    @Composable
    private fun Content(context: Context, source: WidgetSource, gathered: Gathered, sizes: Int) {
        val size = LocalSize.current
        val picture = remember(gathered, size) { draw(context, source, gathered, size.width, size.height, sizes) }
        val content = gathered.content
        val corner = if (Build.VERSION.SDK_INT >= 31) {
            GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
        } else {
            GlanceModifier
        }
        Box(GlanceModifier.fillMaxSize().then(corner).clickable(open(context, content.today))) {
            Image(
                provider = ImageProvider(picture.bitmap),
                contentDescription = content.scene.locale.longDate(content.today),
                modifier = GlanceModifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
            when (kind) {
                WidgetKind.Today -> Unit
                WidgetKind.Upcoming -> RowButtons(context, content, picture)
                WidgetKind.Month -> DayButtons(context, content, picture)
            }
        }
    }

    @Composable
    private fun RowButtons(context: Context, content: WidgetContent, picture: Picture) {
        val rows = picture.painter.rows(picture.size)
        val first = rows.firstOrNull() ?: return
        Column(GlanceModifier.fillMaxSize().padding(start = picture.dp(first.left), top = picture.dp(first.top))) {
            rows.forEachIndexed { index, row ->
                val event = content.upcoming[index]
                val date = maxOf(event.startDate, content.today)
                Box(GlanceModifier.size(picture.dp(row.width), picture.dp(row.height)).clickable(open(context, date))) {}
            }
        }
    }

    @Composable
    private fun DayButtons(context: Context, content: WidgetContent, picture: Picture) {
        val grid = content.scene.grid
        val metrics = picture.painter.monthGrid(picture.size)
        Column(GlanceModifier.fillMaxSize().padding(top = picture.dp(metrics.top))) {
            for (row in 0 until grid.rows) {
                Row(GlanceModifier.height(picture.dp(metrics.cell.height)).padding(start = picture.dp(metrics.left))) {
                    for (column in 0..6) {
                        val cell = GlanceModifier.size(picture.dp(metrics.cell.width), picture.dp(metrics.cell.height))
                        val date = grid.dateAt(column, row)
                        Box(if (date == null) cell else cell.clickable(open(context, date))) {}
                    }
                }
            }
        }
    }

    private fun open(context: Context, date: LocalDate) = actionStartActivity(MainActivity.dayIntent(context, date))

    private suspend fun gather(source: WidgetSource, state: Preferences, rightToLeft: Boolean): Gathered {
        val today = Clock.System.todayIn(TimeZoneContext.System.currentTimeZone())
        return Gathered(keyOf(state), state[WidgetThemeKey], source.content(state[WidgetThemeKey], today, rightToLeft))
    }

    private fun keyOf(state: Preferences) = state[WidgetRevisionKey] to state[WidgetThemeKey]

    private fun draw(context: Context, source: WidgetSource, gathered: Gathered, width: Dp, height: Dp, sizes: Int): Picture {
        val screenDensity = context.resources.displayMetrics.density
        val wanted = width.value * height.value * screenDensity * screenDensity * 4
        val scale = minOf(1f, sqrt(bitmapBudget(context) / sizes / wanted))
        val density = screenDensity * scale
        val size = Size(width.value * density, height.value * density)
        val painter = source.painter(
            gathered.content, gathered.theme, size.width.toInt().coerceIn(200, 1200), createFontFamilyResolver(context), Density(density),
        )
        return Picture(painter.paint(kind, size).asAndroidBitmap(), painter, size, density)
    }

    /** Four fifths of the system's limit, which is one and a half screens of 32-bit pixels. */
    private fun bitmapBudget(context: Context): Float {
        val windows = context.getSystemService(WindowManager::class.java)
        val (width, height) = if (Build.VERSION.SDK_INT >= 30) {
            windows.maximumWindowMetrics.bounds.run { width() to height() }
        } else {
            context.resources.displayMetrics.run { widthPixels to heightPixels }
        }
        return 6f * width * height * 0.8f
    }

    private suspend fun sizeCount(context: Context, id: GlanceId): Int =
        GlanceAppWidgetManager(context).getAppWidgetSizes(id).size.coerceAtLeast(2)

    private class Gathered(val key: Pair<Long?, String?>, val theme: String?, val content: WidgetContent)

    private class Picture(val bitmap: Bitmap, val painter: WidgetPainter, val size: Size, private val density: Float) {
        fun dp(pixels: Float): Dp = (pixels / density).dp
    }
}

class TodayWidget : CalendarWidget(WidgetKind.Today)

class UpcomingWidget : CalendarWidget(WidgetKind.Upcoming)

class MonthWidget : CalendarWidget(WidgetKind.Month)

abstract class CalendarWidgetReceiver(override val glanceAppWidget: GlanceAppWidget) : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MidnightReceiver.schedule(context)
    }
}

class TodayWidgetReceiver : CalendarWidgetReceiver(TodayWidget())

class UpcomingWidgetReceiver : CalendarWidgetReceiver(UpcomingWidget())

class MonthWidgetReceiver : CalendarWidgetReceiver(MonthWidget())
