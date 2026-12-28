package app.mewnth.data

import app.mewnth.platform.Preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber

data class SettingsState(
    val themeId: String,
    val weekStart: DayOfWeek?,
    val showDeviceCalendars: Boolean,
    val hiddenCalendars: Set<String>,
)

class Settings(private val preferences: Preferences) {
    private val mutable = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = mutable.asStateFlow()

    fun setTheme(id: String) = save("theme", id)

    fun setWeekStart(day: DayOfWeek?) = save("weekStart", day?.isoDayNumber?.toString())

    fun setShowDeviceCalendars(show: Boolean) = save("deviceCalendars", show.toString())

    fun setCalendarHidden(id: String, hidden: Boolean) {
        val ids = state.value.hiddenCalendars.let { if (hidden) it + id else it - id }
        save("hiddenCalendars", ids.joinToString("\n"))
    }

    private fun save(key: String, value: String?) {
        preferences.set(key, value)
        mutable.value = read()
    }

    private fun read() = SettingsState(
        themeId = preferences.get("theme") ?: ThemeLibrary.DefaultTheme,
        weekStart = preferences.get("weekStart")?.toIntOrNull()?.let(::DayOfWeek),
        showDeviceCalendars = preferences.get("deviceCalendars") == "true",
        hiddenCalendars = preferences.get("hiddenCalendars")?.split("\n")?.filter { it.isNotEmpty() }?.toSet().orEmpty(),
    )
}
