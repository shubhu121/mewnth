package app.mewnth.platform

import android.content.Context
import android.icu.text.DateFormatSymbols
import android.icu.text.NumberFormat
import android.icu.util.Calendar
import android.text.format.DateFormat
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import app.mewnth.model.timeOfMinute
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class AndroidLocale(context: Context) : LocaleInfo {
    private val locale: Locale = context.resources.configuration.locales[0]
    private val symbols = DateFormatSymbols.getInstance(locale)
    private val week = Calendar.getInstance(locale).weekData
    private val long = pattern("EEEEdMMMM")
    private val medium = pattern("EEEdMMM")

    override val is24Hour: Boolean = DateFormat.is24HourFormat(context)
    private val clock = pattern(if (is24Hour) "Hm" else "hm")

    override val firstDayOfWeek: DayOfWeek = isoDay(week.firstDayOfWeek)
    override val weekend: Set<DayOfWeek> = generateSequence(week.weekendOnset) { it % 7 + 1 }
        .take((week.weekendCease - week.weekendOnset).mod(7) + 1)
        .map(::isoDay)
        .toSet()

    override fun monthName(month: Int): String = months(DateFormatSymbols.WIDE)[month - 1]

    override fun shortMonthName(month: Int): String = months(DateFormatSymbols.ABBREVIATED)[month - 1]

    override fun narrowWeekday(day: DayOfWeek): String = weekdays(DateFormatSymbols.NARROW)[icuDay(day)]

    override fun shortWeekday(day: DayOfWeek): String = weekdays(DateFormatSymbols.ABBREVIATED)[icuDay(day)]

    override fun number(value: Int, minDigits: Int): String = NumberFormat.getIntegerInstance(locale).apply {
        isGroupingUsed = false
        minimumIntegerDigits = minDigits
    }.format(value)

    override fun longDate(date: LocalDate): String = long.format(date.toJavaLocalDate())

    override fun mediumDate(date: LocalDate): String = medium.format(date.toJavaLocalDate())

    override fun time(minuteOfDay: Int): String = clock.format(timeOfMinute(minuteOfDay).toJavaLocalTime())

    private fun months(width: Int) = symbols.getMonths(DateFormatSymbols.STANDALONE, width)

    private fun weekdays(width: Int) = symbols.getWeekdays(DateFormatSymbols.STANDALONE, width)

    private fun pattern(skeleton: String) =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

    /** ICU counts days from Sunday = 1. */
    private fun isoDay(icu: Int) = DayOfWeek((icu + 5) % 7 + 1)

    private fun icuDay(day: DayOfWeek) = day.isoDayNumber % 7 + 1
}
