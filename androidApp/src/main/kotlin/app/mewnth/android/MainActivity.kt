package app.mewnth.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.mewnth.ui.App
import app.mewnth.ui.CalendarState
import app.mewnth.ui.SystemBars
import kotlinx.datetime.LocalDate

class MainActivity : ComponentActivity() {
    private lateinit var state: CalendarState

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Not the activity's enableEdgeToEdge, which puts its own icon colors back whenever the phone is turned, and
        // leaves a pale or dark sheet behind the navigation buttons on Android 8 and 9.
        WindowCompat.enableEdgeToEdge(window)
        (application as MewnthApplication).permissions.attach(this)
        state = CalendarState(mewnth)
        if (savedInstanceState == null) open(intent)
        setContent {
            BackHandler(enabled = state.handlesBack, onBack = state::back)
            App(state, onPictureShown = ::reportFullyDrawn, onSystemBars = ::matchSystemBars)
        }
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
        state.openDayLink(link.lastPathSegment)
    }

    /** The page shows through both bars, so their icons follow the page and not the phone's dark theme. */
    private fun matchSystemBars(bars: SystemBars) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = bars.lightAtTop
            isAppearanceLightNavigationBars = bars.lightAtBottom
        }
    }

    companion object {
        fun dayIntent(context: Context, date: LocalDate): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse("mewnth://day/$date"), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
