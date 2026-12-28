package app.mewnth.android.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.mewnth.android.mewnth
import app.mewnth.android.widget.WidgetRefresher
import kotlinx.coroutines.launch

/** Rings the due reminders. Also runs after a restart, an update, or a clock change, when alarms are lost or wrong. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.mewnth
        val pending = goAsync()
        app.scope.launch {
            try {
                val events = app.events.awaitLoaded().events
                val alarms = app.platform.reminders as ReminderAlarms
                alarms.showDue(events, app.platform.locale())
                alarms.schedule(events)
                if (intent.action != null) WidgetRefresher.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
