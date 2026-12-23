package dev.dumblauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class TodosTest {
    @Test fun `due work comes first, then undated, then later dates`() {
        val due = mapOf("later" to 110L, "today" to 100L, "late" to 95L, "soon" to 101L)
        val todos = listOf("later", "none1", "today", "none2", "late", "soon").map { Item(it, it) }
        assertEquals(
            listOf("late", "today", "none1", "none2", "soon", "later"),
            sortByDue(todos, 100) { due[it] }.map { it.id },
        )
    }
}
