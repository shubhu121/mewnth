package app.mewnth.android

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.FrameMetrics
import android.view.MotionEvent
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Watches the real app while [TestResultsActivity] drives it. A provider starts before any activity, which is early
 * enough to see the first frame. It only acts on starts that carry one of the extras below.
 */
class PerformanceProbe : ContentProvider(), Application.ActivityLifecycleCallbacks {
    private val worker by lazy { Handler(HandlerThread("performance").apply { start() }.looper) }
    private val frames = ArrayList<Frame>()
    private var firstFrameAt = CompletableDeferred<Long>()

    private class Frame(val vsyncNanos: Long, val totalMs: Float, val budgetMs: Float)

    override fun onCreate(): Boolean {
        (context!!.applicationContext as Application).registerActivityLifecycleCallbacks(this)
        return true
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity !is MainActivity) return
        activity.window.addOnFrameMetricsAvailableListener(::onFrame, worker)
        val launchedAt = activity.intent.getLongExtra(LaunchedAt, 0)
        when {
            launchedAt > 0 -> measureStart(activity, launchedAt)
            activity.intent.getBooleanExtra(TurnPages, false) -> measureTurns(activity)
        }
    }

    private fun onFrame(window: Window, metrics: FrameMetrics, dropped: Int) {
        val vsync = metrics.getMetric(FrameMetrics.VSYNC_TIMESTAMP)
        val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) {
            firstFrameAt.complete((metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP) + total) / 1_000_000)
        }
        val refresh = window.decorView.display?.refreshRate ?: 60f
        val budget = if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) / 1_000_000f else 1000f / refresh
        synchronized(frames) { frames += Frame(vsync, total / 1_000_000f, budget) }
    }

    private fun measureStart(activity: ComponentActivity, launchedAt: Long) {
        val pictureAt = CompletableDeferred<Long>()
        activity.fullyDrawnReporter.addOnReportDrawnListener {
            Choreographer.getInstance().postFrameCallback { pictureAt.complete(SystemClock.uptimeMillis()) }
        }
        activity.lifecycleScope.launch {
            val start = Measurements.Start(firstFrameAt.await() - launchedAt, pictureAt.await() - launchedAt)
            Log.i(Tag, "start page=${start.firstPageMs} picture=${start.pictureMs}")
            Measurements(activity).add(start)
            delay(700)
            activity.finish()
        }
    }

    /** Turns ten months in every theme with real touch events, so the whole path from finger to screen is measured. */
    private fun measureTurns(activity: ComponentActivity) {
        val app = activity.mewnth
        val chosen = app.settings.state.value.themeId
        activity.lifecycleScope.launch {
            try {
                for (theme in app.themes.ids) {
                    app.settings.setTheme(theme)
                    delay(1500)
                    synchronized(frames) { frames.clear() }
                    repeat(10) { turn ->
                        swipe(activity, forward = turn < 5)
                        delay(850)
                    }
                    val seen = synchronized(frames) { frames.toList() }
                    val result = summary(app.themes.pack(theme).name, seen)
                    Log.i(Tag, "turns ${result.theme} frames=${result.frames} late=${result.late} worst=${result.worstMs} typical=${result.typicalMs} hz=${result.hertz}")
                    Measurements(activity).add(result)
                }
            } finally {
                app.settings.setTheme(chosen)
            }
            activity.finish()
        }
    }

    private fun summary(theme: String, seen: List<Frame>): Measurements.Turns {
        val durations = seen.map { it.totalMs }.sorted()
        val gaps = seen.zipWithNext { a, b -> (b.vsyncNanos - a.vsyncNanos) / 1_000_000f }.filter { it in 1f..50f }.sorted()
        return Measurements.Turns(
            theme = theme,
            frames = seen.size,
            late = seen.count { it.totalMs > it.budgetMs },
            worstMs = durations.lastOrNull() ?: 0f,
            typicalMs = durations.getOrElse(durations.size / 2) { 0f },
            hertz = gaps.getOrNull(gaps.size / 2)?.let { (1000 / it).roundToInt() } ?: 0,
        )
    }

    private suspend fun swipe(activity: Activity, forward: Boolean) {
        val view = activity.window.decorView
        val from = view.width * if (forward) 0.82f else 0.22f
        val to = view.width * if (forward) 0.22f else 0.82f
        val y = view.height * 0.5f
        val downAt = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float) {
            val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x, y, 0)
            activity.dispatchTouchEvent(event)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, from)
        var progress = 0f
        while (progress < 1f) {
            nextFrame()
            progress = ((SystemClock.uptimeMillis() - downAt) / SwipeMs).coerceAtMost(1f)
            send(MotionEvent.ACTION_MOVE, from + (to - from) * progress)
        }
        send(MotionEvent.ACTION_UP, to)
    }

    private suspend fun nextFrame() {
        val frame = CompletableDeferred<Unit>()
        Choreographer.getInstance().postFrameCallback { frame.complete(Unit) }
        frame.await()
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0

    companion object {
        const val LaunchedAt = "measureLaunchedAt"
        const val TurnPages = "measureTurns"
        private const val Tag = "MewnthPerf"
        private const val SwipeMs = 180f
    }
}
