package app.mewnth

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.mewnth.data.SeriesScope
import app.mewnth.db.MewnthDatabase
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Phones that already have the app keep what is on them. */
class DatabaseUpdateTest {
    @Test
    fun eventsFromTheFirstVersionAreKept() = runBlocking {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        listOf(
            """CREATE TABLE event (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, note TEXT NOT NULL,
                start_day INTEGER NOT NULL, start_minute INTEGER, end_day INTEGER NOT NULL, end_minute INTEGER,
                repeat TEXT NOT NULL, repeat_until INTEGER, reminder_minutes INTEGER)""",
            "CREATE TABLE skipped_date (event_id INTEGER NOT NULL, day INTEGER NOT NULL, PRIMARY KEY (event_id, day))",
            "CREATE TABLE sticker (day INTEGER PRIMARY KEY NOT NULL, image TEXT NOT NULL, tilt REAL NOT NULL)",
        ).forEach { driver.execute(null, it, 0) }
        val start = LocalDate(2027, 1, 31)
        val day = start.toEpochDays()
        driver.execute(null, "INSERT INTO event VALUES (7, 'Rent', 'Transfer', $day, 540, $day, 600, 'Monthly', NULL, 10)", 0)
        driver.execute(null, "INSERT INTO skipped_date VALUES (7, ${LocalDate(2027, 3, 31).toEpochDays()})", 0)
        driver.execute(null, "INSERT INTO sticker VALUES ($day, 'doodle/stickers/love.webp', 4.0)", 0)
        MewnthDatabase.Schema.migrate(driver, 1, MewnthDatabase.Schema.version)

        val app = Mewnth(TestPlatform(database = { driver }))
        val event = app.events.awaitLoaded().events.single()
        assertEquals(listOf("Rent", "Transfer", start, 540, 10), listOf(event.title, event.note, event.startDate, event.startMinute, event.reminderMinutes))
        assertEquals(setOf(start), app.events.contents.value.stickers.keys)
        fun dates() = runBlocking { app.occurrences(LocalDate(2027, 1, 1), LocalDate(2027, 5, 31)).map { it.startDate } }
        assertEquals(listOf(start, LocalDate(2027, 5, 31)), dates())
        app.events.save(event.copy(title = "Rent due"), event, start, SeriesScope.All)
        assertEquals(listOf(start, LocalDate(2027, 5, 31)), dates())
    }
}
