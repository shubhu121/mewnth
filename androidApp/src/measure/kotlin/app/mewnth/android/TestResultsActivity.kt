package app.mewnth.android

import android.app.Activity
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.profileinstaller.ProfileVerifier

/**
 * The "Mewnth speed test" icon. It lives in a process of its own, so it can stop the app and open it cold, time after
 * time, and then show the results in plain words.
 */
class TestResultsActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val measurements by lazy { Measurements(this) }
    private lateinit var text: TextView
    private lateinit var run: Button
    private lateinit var copy: Button
    private var startsLeft = 0
    private var turnsLeft = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val space = (20 * resources.displayMetrics.density).toInt()
        text = TextView(this).apply {
            textSize = 15f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.rgb(35, 28, 43))
            setTextIsSelectable(true)
        }
        run = Button(this).apply { setOnClickListener { begin() } }
        copy = Button(this).apply {
            text = "Copy results"
            setOnClickListener {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Mewnth speed test", this@TestResultsActivity.text.text))
                text = "Copied"
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(space, space * 2, space, space * 2)
            addView(text)
            addView(run)
            addView(copy)
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.rgb(255, 253, 248))
            addView(column)
            if (Build.VERSION.SDK_INT >= 30) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    view.setPadding(0, bars.top, 0, bars.bottom)
                    insets
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        when {
            startsLeft > 0 -> handler.postDelayed(::openCold, 900)
            turnsLeft -> handler.postDelayed(::turnPages, 900)
            else -> show()
        }
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        super.onPause()
    }

    private fun begin() {
        measurements.clear()
        startsLeft = Starts
        turnsLeft = true
        text.text = "Testing. Please leave the phone alone for about a minute and a half."
        run.isEnabled = false
        copy.isEnabled = false
        handler.postDelayed(::openCold, 600)
    }

    private fun openCold() {
        startsLeft--
        val running = getSystemService(ActivityManager::class.java).runningAppProcesses.orEmpty()
        running.filter { it.processName == packageName }.forEach { Process.killProcess(it.pid) }
        handler.postDelayed({
            startActivity(app().putExtra(PerformanceProbe.LaunchedAt, SystemClock.uptimeMillis()))
        }, 500)
    }

    private fun turnPages() {
        turnsLeft = false
        startActivity(app().putExtra(PerformanceProbe.TurnPages, true))
    }

    private fun app() = Intent(this, MainActivity::class.java)

    private fun show() {
        val starts = measurements.starts()
        val turns = measurements.turns()
        run.isEnabled = true
        run.text = if (starts.isEmpty()) "Start the test" else "Run it again"
        copy.isEnabled = starts.isNotEmpty()
        copy.text = "Copy results"
        text.text = if (starts.isEmpty()) Introduction else results(starts, turns)
    }

    private fun results(starts: List<Measurements.Start>, turns: List<Measurements.Turns>) = buildString {
        appendLine("MEWNTH SPEED TEST")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}")
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        appendLine("Android ${Build.VERSION.RELEASE}, app $version")
        appendLine("Code compiled by the phone: ${compiled()}")
        appendLine()

        val pages = starts.map { it.firstPageMs }.sorted()
        val pictures = starts.map { it.pictureMs }.sorted()
        appendLine("OPENING THE APP (${starts.size} cold starts)")
        appendLine("Calendar shown: ${pages[pages.size / 2]} ms")
        appendLine("  best ${pages.first()}, worst ${pages.last()}")
        appendLine("With its picture: ${pictures[pictures.size / 2]} ms")
        appendLine("  best ${pictures.first()}, worst ${pictures.last()}")
        appendLine("Goal under 500 ms: ${if (pages[pages.size / 2] < 500) "met" else "missed"}")
        appendLine()

        appendLine("TURNING MONTHS (10 per theme)")
        if (turns.size < 5) appendLine("Not finished. Please run it again.")
        turns.forEach {
            appendLine("${it.theme}: ${it.late} of ${it.frames} frames late")
            appendLine("  ${it.hertz} Hz, typical %.1f ms, worst %.1f ms".format(it.typicalMs, it.worstMs))
        }
    }

    private fun compiled(): String = runCatching {
        val status = ProfileVerifier.getCompilationStatusAsync().get(2, java.util.concurrent.TimeUnit.SECONDS)
        when {
            status.isCompiledWithProfile -> "yes"
            status.hasProfileEnqueuedForCompilation() -> "not yet, it happens overnight"
            else -> "no"
        }
    }.getOrDefault("unknown")

    private companion object {
        const val Starts = 10
        const val Introduction = "MEWNTH SPEED TEST\n\nThis opens Mewnth ten times and turns some months in every theme, " +
            "by itself. It takes about a minute and a half.\n\nThe results stay on this phone. They contain the phone's " +
            "model and timings, and nothing from your calendar.\n"
    }
}
