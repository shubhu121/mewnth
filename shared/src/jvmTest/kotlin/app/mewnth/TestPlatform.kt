package app.mewnth

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mewnth.db.MewnthDatabase
import app.mewnth.model.CalendarEvent
import app.mewnth.model.Occurrence
import app.mewnth.model.timeOfMinute
import app.mewnth.platform.DeviceCalendar
import app.mewnth.platform.DeviceCalendars
import app.mewnth.platform.LocaleInfo
import app.mewnth.platform.Platform
import app.mewnth.platform.Preferences
import app.mewnth.platform.Reminders
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/** A clock that stands still at noon. */
fun fixedClock(date: LocalDate): Clock = object : Clock {
    private val noon = date.atStartOfDayIn(TimeZoneContext.System.currentTimeZone()) + 12.hours
    override fun now() = noon
}

/** Runs the shared code on a desktop JVM, so pages can be tested and rendered without a phone. */
class TestPlatform(
    private val language: Locale = Locale.UK,
    private val database: () -> SqlDriver = { JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also(MewnthDatabase.Schema::create) },
) : Platform {
    val scheduled = mutableListOf<List<CalendarEvent>>()
    var deviceEvents = emptyList<Occurrence>()

    override val preferences = object : Preferences {
        private val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun set(key: String, value: String?) {
            if (value == null) values.remove(key) else values[key] = value
        }
    }

    override val deviceCalendars = object : DeviceCalendars {
        override val changes = emptyFlow<Unit>()
        override fun isAllowed() = true
        override suspend fun requestAccess() = true
        override suspend fun calendars() = emptyList<DeviceCalendar>()
        override suspend fun occurrences(from: LocalDate, to: LocalDate) =
            deviceEvents.filter { it.startDate <= to && it.endDate >= from }
    }

    override val reminders = object : Reminders {
        override suspend fun requestPermission() = true
        override fun schedule(events: List<CalendarEvent>) {
            scheduled += events
        }
    }

    override fun openDatabase(): SqlDriver = database()

    override fun readAsset(path: String): ByteArray =
        checkNotNull(javaClass.classLoader.getResourceAsStream("composeResources/app.mewnth.resources/files/$path")) { path }
            .readBytes()

    override fun decodeImage(bytes: ByteArray, maxWidth: Int, drawable: Boolean): ImageBitmap {
        val image = Image.makeFromEncoded(bytes)
        if (image.width <= maxWidth) return image.toComposeImageBitmap()
        val bitmap = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(maxWidth, image.height * maxWidth / image.width)) }
        image.scalePixels(checkNotNull(bitmap.peekPixels()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), false)
        return Image.makeFromBitmap(bitmap).toComposeImageBitmap()
    }

    override fun fontFamily(assetPath: String) = FontFamily(Font(assetPath, readAsset(assetPath)))

    override fun locale(): LocaleInfo = TestLocale(language)

    override fun refreshWidgets() = Unit
}

private class TestLocale(private val locale: Locale) : LocaleInfo {
    override val firstDayOfWeek = DayOfWeek(WeekFields.of(locale).firstDayOfWeek.value)
    override val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    override val is24Hour = true
    override fun monthName(month: Int): String =
        java.time.Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, locale)
    override fun shortMonthName(month: Int): String =
        java.time.Month.of(month).getDisplayName(TextStyle.SHORT_STANDALONE, locale)
    override fun narrowWeekday(day: DayOfWeek): String = name(day, TextStyle.NARROW_STANDALONE)
    override fun shortWeekday(day: DayOfWeek): String = name(day, TextStyle.SHORT_STANDALONE)
    override fun number(value: Int, minDigits: Int): String = String.format(locale, "%0${minDigits}d", value)
    override fun longDate(date: LocalDate): String =
        DateTimeFormatter.ofPattern("EEEE d MMMM", locale).format(date.toJavaLocalDate())
    override fun mediumDate(date: LocalDate): String =
        DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(date.toJavaLocalDate())
    override fun time(minuteOfDay: Int): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(timeOfMinute(minuteOfDay).toJavaLocalTime())

    private fun name(day: DayOfWeek, style: TextStyle) =
        java.time.DayOfWeek.of(day.isoDayNumber).getDisplayName(style, locale)
}
