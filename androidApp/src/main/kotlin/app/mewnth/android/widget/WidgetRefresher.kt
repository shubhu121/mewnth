package app.mewnth.android.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import app.mewnth.android.mewnth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

object WidgetRefresher {
    private val widgets: List<GlanceAppWidget> get() = listOf(TodayWidget(), UpcomingWidget(), MonthWidget())
    private var pending: Job? = null

    /** Redraws every placed widget soon. Edits that come close together are drawn once. */
    fun refresh(context: Context) {
        pending?.cancel()
        pending = context.mewnth.scope.launch {
            delay(150)
            refreshNow(context)
        }
    }

    suspend fun refreshNow(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        var placed = false
        for (widget in widgets) for (id in manager.getGlanceIds(widget.javaClass)) {
            placed = true
            redraw(context, widget, id)
        }
        if (placed) MidnightReceiver.schedule(context)
    }

    suspend fun setTheme(context: Context, id: GlanceId, theme: String?) {
        updateAppWidgetState(context, id) { if (theme == null) it.remove(WidgetThemeKey) else it[WidgetThemeKey] = theme }
        val manager = GlanceAppWidgetManager(context)
        widgets.firstOrNull { id in manager.getGlanceIds(it.javaClass) }?.let { redraw(context, it, id) }
    }

    private suspend fun redraw(context: Context, widget: GlanceAppWidget, id: GlanceId) {
        updateAppWidgetState(context, id) { it[WidgetRevisionKey] = System.nanoTime() }
        widget.update(context, id)
    }
}

/** Turns the widgets to the new day. */
class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        context.mewnth.scope.launch {
            try {
                WidgetRefresher.refreshNow(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun schedule(context: Context) {
            val zone = TimeZoneContext.System.currentTimeZone()
            val midnight = Clock.System.todayIn(zone).plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()
            val alarms = context.getSystemService(AlarmManager::class.java)
            val ring = PendingIntent.getBroadcast(
                context, 1, Intent(context, MidnightReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC, midnight, ring)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC, midnight, ring)
            }
        }
    }
}
