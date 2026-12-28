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
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window

/** Logs how long the first frame took, and how frames did in every burst of drawing, under the tag MewnthPerf. */
class PerformanceLog : ContentProvider(), Application.ActivityLifecycleCallbacks {
    private val worker by lazy { Handler(HandlerThread("performance").apply { start() }.looper) }
    private val frames = ArrayList<Frame>()
    private var started = false

    private class Frame(val totalMs: Float, val deadlineMs: Float, val uiMs: Float, val gpuMs: Float)

    override fun onCreate(): Boolean {
        (context!!.applicationContext as Application).registerActivityLifecycleCallbacks(this)
        return true
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        activity.window.addOnFrameMetricsAvailableListener(::onFrame, worker)
        val display = if (Build.VERSION.SDK_INT >= 30) activity.display else null
        Log.i(Tag, "device=${Build.MODEL} sdk=${Build.VERSION.SDK_INT} refresh=${display?.refreshRate} modes=${display?.supportedModes?.map { it.refreshRate }}")
    }

    private fun onFrame(window: Window, metrics: FrameMetrics, dropped: Int) {
        if (!started && metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) {
            started = true
            Log.i(Tag, "first frame ${SystemClock.uptimeMillis() - Process.getStartUptimeMillis()} ms after process start")
        }
        fun ms(id: Int) = metrics.getMetric(id) / 1_000_000f
        val deadline = if (Build.VERSION.SDK_INT >= 31) ms(FrameMetrics.DEADLINE) else 16.6f
        val gpu = if (Build.VERSION.SDK_INT >= 31) ms(FrameMetrics.GPU_DURATION) else 0f
        val ui = ms(FrameMetrics.INPUT_HANDLING_DURATION) + ms(FrameMetrics.ANIMATION_DURATION) +
            ms(FrameMetrics.LAYOUT_MEASURE_DURATION) + ms(FrameMetrics.DRAW_DURATION)
        frames += Frame(ms(FrameMetrics.TOTAL_DURATION), deadline, ui, gpu)
        worker.removeCallbacks(report)
        worker.postDelayed(report, 700)
    }

    private val report = Runnable {
        val sorted = frames.map { it.totalMs }.sorted()
        fun percentile(p: Float) = sorted[((sorted.size - 1) * p).toInt()]
        val late = frames.filter { it.totalMs > it.deadlineMs }
        Log.i(
            Tag,
            "burst frames=${frames.size} late=${late.size} p50=${percentile(0.5f)} p90=${percentile(0.9f)} p99=${percentile(0.99f)} " +
                "max=${sorted.last()} deadline=${frames.last().deadlineMs} ui50=${frames.map { it.uiMs }.sorted()[frames.size / 2]} " +
                "gpu50=${frames.map { it.gpuMs }.sorted()[frames.size / 2]} late(ui/total)=${late.take(6).map { "${it.uiMs}/${it.totalMs}" }}",
        )
        frames.clear()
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

    private companion object {
        const val Tag = "MewnthPerf"
    }
}
