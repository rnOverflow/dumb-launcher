package dev.dumblauncher

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    @Test fun `the clock glows faintly in the dark and gets brighter with the room`() {
        assertEquals(0.02f, clockBrightness(0f), 0.001f)
        assertTrue(clockBrightness(10f) < 0.06f)
        assertEquals(0.3f, clockBrightness(50_000f), 0.001f)
        assertTrue(listOf(0f, 5f, 50f, 300f, 1000f).map(::clockBrightness).zipWithNext().all { (a, b) -> a < b })
    }

    @Test fun `every kept quote gets its turn, one in four`() {
        val shown = (1..24).map { keptIndex(it, 3) }
        assertEquals(6, shown.count { it != null })
        assertEquals(setOf(0, 1, 2), shown.filterNotNull().toSet())
        assertTrue((1..24).all { keptIndex(it, 0) == null })
    }

    @Test fun `the day fills up from midnight to midnight`() =
        assertEquals(listOf(0, 50, 99), listOf("00:00", "12:00", "23:59").map { dayPercent(LocalTime.parse(it)) })

    @Test fun `a week runs from Monday to Sunday`() {
        val monday = LocalDate.of(2026, 12, 21)
        assertTrue((0L..6L).all { mondayOf(monday.plusDays(it)) == monday })
        assertEquals(monday.plusWeeks(1), mondayOf(monday.plusDays(7)))
    }
}
