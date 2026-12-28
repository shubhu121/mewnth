package app.mewnth.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import app.cash.sqldelight.db.SqlDriver
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Occurrence
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** Everything the shared code needs from the system it runs on. */
interface Platform {
    val preferences: Preferences
    val deviceCalendars: DeviceCalendars
    val reminders: Reminders

    fun openDatabase(): SqlDriver

    fun readAsset(path: String): ByteArray

    /** [drawable] images may live in GPU memory; others can be drawn into another bitmap. */
    fun decodeImage(bytes: ByteArray, maxWidth: Int, drawable: Boolean): ImageBitmap

    fun fontFamily(assetPath: String): FontFamily

    fun locale(): LocaleInfo

    fun refreshWidgets()
}

interface Preferences {
    fun get(key: String): String?
    fun set(key: String, value: String?)
}

interface LocaleInfo {
    val firstDayOfWeek: DayOfWeek
    val weekend: Set<DayOfWeek>
    val is24Hour: Boolean
    fun monthName(month: Int): String
    fun shortMonthName(month: Int): String
    fun narrowWeekday(day: DayOfWeek): String
    fun shortWeekday(day: DayOfWeek): String
    fun number(value: Int, minDigits: Int = 1): String
    fun longDate(date: LocalDate): String
    fun mediumDate(date: LocalDate): String
    fun time(minuteOfDay: Int): String
}

data class DeviceCalendar(val id: String, val name: String, val account: String, val color: Int)

interface DeviceCalendars {
    val changes: Flow<Unit>
    fun isAllowed(): Boolean
    suspend fun requestAccess(): Boolean
    suspend fun calendars(): List<DeviceCalendar>
    suspend fun occurrences(from: LocalDate, to: LocalDate): List<Occurrence>
}

interface Reminders {
    suspend fun requestPermission(): Boolean
    fun schedule(events: List<CalendarEvent>)
}
