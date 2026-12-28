package app.mewnth.ui

import androidx.compose.runtime.Composable
import app.mewnth.resources.Res
import app.mewnth.resources.a11y_event_count
import app.mewnth.resources.a11y_today
import app.mewnth.resources.next_month
import app.mewnth.resources.previous_month
import org.jetbrains.compose.resources.stringResource

/** Spoken text for the page, resolved once instead of once per date. */
class PageWords(val nextMonth: String, val previousMonth: String, private val today: String, private val events: String) {
    fun day(date: String, count: Int, isToday: Boolean): String = buildString {
        if (isToday) append(today).append(", ")
        append(date)
        if (count > 0) append(", ").append(events.replace("#", count.toString()))
    }
}

@Composable
fun pageWords() = PageWords(
    nextMonth = stringResource(Res.string.next_month),
    previousMonth = stringResource(Res.string.previous_month),
    today = stringResource(Res.string.a11y_today),
    events = stringResource(Res.string.a11y_event_count),
)
