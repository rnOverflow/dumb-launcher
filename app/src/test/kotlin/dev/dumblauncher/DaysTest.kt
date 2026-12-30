package dev.dumblauncher

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class DaysTest {
    private val hour = 60 * 60_000L
    private val start = 1_000 * DAY

    @Test fun `a day comes back as it was saved`() {
        val full = DayLog(
            start, start + hour, "Up.", listOf("Call the bank", "Run 5 km"), listOf("Read"), 50, 192,
            listOf(AppTime("Google Maps", 42), AppTime("Phone", 3)), "Ship it", true,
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

    @Test fun `a forgotten day counts as slept through after 4 hours without the phone`() {
        val today = DayLog(start)
        assertEquals(start + 20 * hour, nextAsk(today, null, 0, start + 16 * hour))
        // Four quiet hours in the middle of the day are not a night.
        assertEquals(start + 12 * hour, nextAsk(today, null, 0, start + 2 * hour))
        assertEquals(start + 21 * hour, nextAsk(today, null, start + 21 * hour, start + 16 * hour))
        assertEquals(start + DAY, nextAsk(today, null, 0, start + 22 * hour))
        // Not used since the day began: nothing to go by.
        assertEquals(start + DAY, nextAsk(today, null, 0, start - hour))
    }

    @Test fun `a changed goal is not done yet`() {
        val done = DayLog(start, goal = "Run", isGoalDone = true)
        assertEquals(done, done.withGoal(" Run "))
        assertEquals(DayLog(start, goal = "Swim"), done.withGoal("Swim"))
    }

    @Test fun `averages go over the days, also around midnight`() {
        val utc = ZoneOffset.UTC
        val late = DayLog(start + 23 * hour, start + 33 * hour, phone = 60, goal = "a", isGoalDone = true)
        val early = DayLog(start + 2 * DAY + hour, start + 2 * DAY + 13 * hour, phone = 120, goal = "b")
        val running = DayLog(start + 4 * DAY)
        assertEquals(DaysSummary(0, 11 * 60, 90, 1, 2), summarize(listOf(late, early), utc))
        assertEquals(DaysSummary(0, 11 * 60, 90, 1, 2), summarize(listOf(late, early, running), utc))
        assertEquals(DaysSummary(null, null, null, 0, 0), summarize(emptyList(), utc))
        // Logging off and on again on one date makes one longer day.
        val again = late.copy(start = late.start - 3 * hour, end = late.start - 2 * hour)
        assertEquals(DaysSummary(20 * 60, 11 * 60, 120, 2, 2), summarize(listOf(late, again), utc))
    }
}
