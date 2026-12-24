package dev.dumblauncher

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotesTest {
    private fun lines(name: String) = File("src/main/res/raw/$name.txt").readLines()
    private val book = QuoteBook(lines("quotes"), lines("quote_starts"), lines("quote_ends"))

    @Test fun `no quote repeats until every one has been shown`() {
        val shown = (0 until book.size).map { book.quote(seed = 7, index = it) }
        assertEquals(book.size, shown.toSet().size)
        assertTrue(book.size > 2500)
    }

    @Test fun `whole quotes come before the combined ones`() =
        assertEquals(lines("quotes").toSet(), (0 until lines("quotes").size).map { book.quote(7, it) }.toSet())

    @Test fun `it carries on after the last one, in a new order`() {
        val first = (0 until 50).map { book.quote(7, it) }
        val second = (0 until 50).map { book.quote(7, book.size + it) }
        assertTrue(first != second)
    }

    @Test fun `different phones get a different order`() =
        assertTrue((0 until 20).map { book.quote(1, it) } != (0 until 20).map { book.quote(2, it) })
}
