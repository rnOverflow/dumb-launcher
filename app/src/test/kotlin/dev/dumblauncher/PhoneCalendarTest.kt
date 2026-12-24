package dev.dumblauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneCalendarTest {
    private fun event(id: Long, start: Long, allDay: Boolean, days: LongRange) =
        Event(id, "$id", start, start + 1, allDay, days.first, days.last, 0)

    @Test fun `a day lists all-day events first, then by time, with ones that last several days`() {
        val events = listOf(
            event(1, 900, false, 10L..10L), event(2, 800, false, 10L..10L),
            event(3, 850, true, 9L..11L), event(4, 100, false, 11L..11L),
        )
        assertEquals(listOf(3L, 2L, 1L), eventsOn(10, events).map { it.id })
        assertEquals(listOf(3L), eventsOn(9, events).map { it.id })
        assertEquals(emptyList<Event>(), eventsOn(12, events))
    }

    @Test fun `new events go to the chosen calendar, else the main Google one`() {
        val local = CalendarInfo(1, "phone", "me", isGoogle = false, isPrimary = true)
        val shared = CalendarInfo(2, "family", "me", isGoogle = true, isPrimary = false)
        val main = CalendarInfo(3, "me", "me", isGoogle = true, isPrimary = true)
        val all = listOf(local, shared, main)
        assertEquals(main, pickCalendar(all, -1))
        assertEquals(shared, pickCalendar(all, 2))
        assertEquals(main, pickCalendar(all, 99)) // The chosen one was removed.
        assertEquals(local, pickCalendar(listOf(local), -1))
        assertNull(pickCalendar(emptyList(), -1))
    }
}
