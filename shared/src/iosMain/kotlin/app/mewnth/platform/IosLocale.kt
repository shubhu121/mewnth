package app.mewnth.platform

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.currentLocale
import platform.Foundation.preferredLanguages

/** Uses the phone's language even when the app's own texts are not translated to it. */
internal class IosLocale : LocaleInfo {
    private val locale = NSLocale.preferredLanguages.firstOrNull()?.let { NSLocale(it as String) } ?: NSLocale.currentLocale
    private val calendar = NSCalendar(NSCalendarIdentifierGregorian).apply { this.locale = NSLocale.currentLocale }
    private val names = NSDateFormatter().apply { this.locale = this@IosLocale.locale }
    private val long = formatter("EEEEdMMMM")
    private val medium = formatter("EEEdMMM")
    private val clock = NSDateFormatter().apply {
        this.locale = NSLocale.currentLocale
        setLocalizedDateFormatFromTemplate("jmm")
    }
    private val numbers = HashMap<Int, NSNumberFormatter>()

    override val firstDayOfWeek: DayOfWeek = isoDay(NSCalendar.currentCalendar.firstWeekday.toInt())
    override val weekend: Set<DayOfWeek> = (1..7).map { LocalDate(2027, 2, it) }
        .filter { NSCalendar.currentCalendar.isDateInWeekend(date(it, 12, 0)) }
        .map { it.dayOfWeek }
        .toSet()
    override val is24Hour: Boolean = 'a' !in clock.dateFormat

    override fun monthName(month: Int): String = names.standaloneMonthSymbols[month - 1] as String

    override fun shortMonthName(month: Int): String = names.shortStandaloneMonthSymbols[month - 1] as String

    override fun narrowWeekday(day: DayOfWeek): String = names.veryShortStandaloneWeekdaySymbols[day.isoDayNumber % 7] as String

    override fun shortWeekday(day: DayOfWeek): String = names.shortStandaloneWeekdaySymbols[day.isoDayNumber % 7] as String

    override fun number(value: Int, minDigits: Int): String {
        val formatter = numbers.getOrPut(minDigits) {
            NSNumberFormatter().apply {
                this.locale = this@IosLocale.locale
                minimumIntegerDigits = minDigits.toULong()
            }
        }
        return formatter.stringFromNumber(NSNumber(int = value)) ?: value.toString()
    }

    override fun longDate(date: LocalDate): String = long.stringFromDate(date(date, 12, 0))

    override fun mediumDate(date: LocalDate): String = medium.stringFromDate(date(date, 12, 0))

    override fun time(minuteOfDay: Int): String =
        clock.stringFromDate(date(LocalDate(2027, 1, 15), minuteOfDay / 60, minuteOfDay % 60))

    private fun formatter(template: String) = NSDateFormatter().apply {
        this.locale = this@IosLocale.locale
        setLocalizedDateFormatFromTemplate(template)
    }

    private fun date(day: LocalDate, hour: Int, minute: Int): NSDate {
        val parts = NSDateComponents().apply {
            year = day.year.toLong()
            month = day.month.number.toLong()
            setDay(day.day.toLong())
            setHour(hour.toLong())
            setMinute(minute.toLong())
        }
        return checkNotNull(calendar.dateFromComponents(parts))
    }

    /** Foundation counts days from Sunday = 1. */
    private fun isoDay(weekday: Int) = DayOfWeek((weekday + 5) % 7 + 1)
}
