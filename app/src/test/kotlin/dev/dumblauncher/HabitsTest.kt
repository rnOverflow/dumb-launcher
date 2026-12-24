package dev.dumblauncher

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HabitsTest {
    private val today = 100L

    @Test fun `streak counts back from today`() =
        assertEquals(3, streak(setOf(100, 99, 98, 96), today))

    @Test fun `streak survives until today is over`() =
        assertEquals(2, streak(setOf(99, 98), today))

    @Test fun `streak ends after a missed day`() {
        assertEquals(0, streak(setOf(98, 97), today))
        assertEquals(0, streak(emptySet(), today))
    }

    @Test fun `best streak is the longest run ever`() {
        assertEquals(4, bestStreak(setOf(10, 11, 12, 13, 50, 99, 100)))
        assertEquals(0, bestStreak(emptySet()))
    }

    @Test fun `shade gets stronger as more habits are done`() {
        assertEquals(listOf(0, 1, 2, 3, 4), (0..4).map { shade(it, 4) })
        assertEquals(1, shade(1, 10))
        assertEquals(3, shade(8, 12))
        assertEquals(0, shade(0, 0))
    }

    @Test fun `grid starts on the first weekday and ends in this week`() {
        val thursday = LocalDate.of(2026, 12, 24)
        assertEquals(LocalDate.of(2026, 12, 21), gridStart(thursday, 1, DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 13), gridStart(thursday, 2, DayOfWeek.SUNDAY))
    }

    @Test fun `lists survive being saved, whatever is typed`() {
        val items = listOf(Item("1", "Read 10 pages"), Item("2", "Gym"))
        assertEquals(items, decodeItems(encodeItems(items)))
        assertEquals(listOf(Item("3", "a b c")), decodeItems(encodeItems(listOf(Item("3", "a\tb\nc")))))
        assertEquals(emptyList<Item>(), decodeItems(""))
    }

    @Test fun `minutes read naturally`() =
        assertEquals(listOf("0 min", "45 min", "1 h", "2 h 5 min"), listOf(0, 45, 60, 125).map(::minutesText))
}
