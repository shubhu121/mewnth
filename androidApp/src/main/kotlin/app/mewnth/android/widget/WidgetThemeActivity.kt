package app.mewnth.android.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import app.mewnth.android.R
import app.mewnth.android.mewnth
import app.mewnth.ui.WidgetThemeScreen
import kotlinx.coroutines.launch

/** Opened from a long press on a widget, to give that widget a theme of its own. */
class WidgetThemeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        setResult(Activity.RESULT_OK, result)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()

        val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(widgetId)
        lifecycleScope.launch {
            val current = getAppWidgetState(this@WidgetThemeActivity, PreferencesGlanceStateDefinition, glanceId)[WidgetThemeKey]
            setContent {
                WidgetThemeScreen(mewnth, getString(R.string.widget_theme), getString(R.string.widget_theme_follow), current) { theme ->
                    mewnth.scope.launch {
                        WidgetRefresher.setTheme(applicationContext, glanceId, theme)
                        runOnUiThread { finish() }
                    }
                }
            }
        }
    }
}
