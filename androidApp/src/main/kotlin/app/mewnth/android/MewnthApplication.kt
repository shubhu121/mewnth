package app.mewnth.android

import android.app.Application
import android.content.Context
import app.mewnth.Mewnth
import app.mewnth.android.reminders.ReminderAlarms
import app.mewnth.android.widget.WidgetRefresher
import app.mewnth.platform.AndroidPlatform

class MewnthApplication : Application() {
    val permissions = ActivityPermissions()

    val mewnth: Mewnth by lazy {
        Mewnth(
            AndroidPlatform(
                context = this,
                reminders = ReminderAlarms(this, permissions),
                permissions = permissions,
                onWidgetsChanged = { WidgetRefresher.refresh(this) },
            ),
        )
    }
}

val Context.mewnth: Mewnth get() = (applicationContext as MewnthApplication).mewnth
