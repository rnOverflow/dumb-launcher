package dev.dumblauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class DaysTest {
    private val hour = 60 * 60_000L
    private val start = 1_000 * DAY

    @Test fun `a day comes back as it was saved`() {
        val full = DayLog(
            start, start + hour, "Up.", listOf("Call the bank", "Run 5 km"), listOf("Read"), 50, 192,
            listOf(AppTime("Google Maps", 42), AppTime("Phone", 3)),
        )
        assertEquals(full, DayLog.decode(full.encode()))
        val empty = DayLog(start)
        assertEquals(empty, DayLog.decode(empty.encode()))
    }

    @Test fun `it fills up over 24 hours and no further`() {
        val running = DayLog(start)
        assertEquals(listOf(0, 0, 50, 100, 100), listOf(-1, 0, 12, 24, 40).map { running.percent(start + it * hour) })
        assertEquals(25, running.copy(end = start + 6 * hour).percent(start + 20 * hour))
    }

    @Test fun `it asks after some rest, after 24 hours, or when the snooze is over`() {
        assertEquals(0, nextAsk(null, null, 0))
        assertEquals(start + DAY, nextAsk(DayLog(start), null, 0))
        val loggedOff = DayLog(start, start + 16 * hour)
        assertEquals(start + 20 * hour, nextAsk(null, loggedOff, 0))
        assertEquals(start + 22 * hour, nextAsk(null, loggedOff, start + 22 * hour))
        assertEquals(start + DAY, nextAsk(null, DayLog(start, start + DAY), 0))
    }

    @Test fun `app time counts only what was in front during the day`() {
        val events = listOf(
            AppEvent(5, "maps"), // Open since before the day began.
            AppEvent(15, null),
            AppEvent(20, "chat"), AppEvent(30, "maps"), AppEvent(34, null), AppEvent(34, null),
            AppEvent(90, "chat"), // Still open at the end.
        )
        assertEquals(mapOf("maps" to 9L, "chat" to 20L), timePerApp(events, 10, 100))
        assertEquals(emptyMap<String, Long>(), timePerApp(emptyList(), 10, 100))
    }
}
