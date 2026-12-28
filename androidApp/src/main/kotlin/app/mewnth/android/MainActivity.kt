package app.mewnth.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import kotlinx.datetime.LocalDate

class MainActivity : ComponentActivity() {
    private lateinit var state: CalendarState

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        (application as MewnthApplication).permissions.attach(this)
        state = CalendarState(mewnth, lifecycleScope)
        if (savedInstanceState == null) open(intent)
        setContent { App(state, onPictureShown = ::reportFullyDrawn) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    override fun onResume() {
        super.onResume()
        state.refreshToday()
    }

    override fun onDestroy() {
        (application as MewnthApplication).permissions.detach(this)
        super.onDestroy()
    }

    private fun open(intent: Intent) {
        val link = intent.data?.takeIf { it.scheme == "mewnth" && it.host == "day" } ?: return
        val date = link.lastPathSegment?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        state.openDay(date ?: state.today)
    }

    companion object {
        fun dayIntent(context: Context, date: LocalDate): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse("mewnth://day/$date"), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
