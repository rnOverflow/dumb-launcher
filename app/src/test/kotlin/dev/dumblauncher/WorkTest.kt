package dev.dumblauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkTest {
    private val today = 100L

    @Test fun `streak counts back from today`() =
        assertEquals(3, streak(setOf(100, 99, 98, 96), today))

    @Test fun `streak survives until today is over`() =
        assertEquals(2, streak(setOf(99, 98), today))

    @Test fun `streak ends after a missed day`() {
        assertEquals(0, streak(setOf(98, 97), today))
        assertEquals(0, streak(emptySet(), today))
    }

    @Test fun `30-day count includes today and drops older days`() =
        assertEquals(2, doneInLast(30, setOf(100, 71, 70), today))

    @Test fun `work list survives being saved, whatever is typed`() {
        val work = listOf(Work("1", "Read 10 pages"), Work("2", "Gym"))
        assertEquals(work, decodeWork(encodeWork(work)))
        assertEquals(listOf(Work("3", "a b c")), decodeWork(encodeWork(listOf(Work("3", "a\tb\nc")))))
        assertEquals(emptyList<Work>(), decodeWork(""))
    }
}
