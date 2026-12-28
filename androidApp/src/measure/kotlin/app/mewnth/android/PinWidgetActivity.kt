package app.mewnth.android

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle

/** Asks the launcher to place a widget, so a script can set up a home screen: --es widget Month */
class PinWidgetActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val receiver = "app.mewnth.android.widget.${intent.getStringExtra("widget")}WidgetReceiver"
        getSystemService(AppWidgetManager::class.java).requestPinAppWidget(ComponentName(this, receiver), null, null)
    }
}
