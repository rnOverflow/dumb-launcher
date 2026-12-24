package dev.dumblauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {
    private val saved = mapOf(
        "notes" to "line one\nline\ttwo \\n not a break \u201cquoted\u201d \uD83D\uDE00",
        "empty" to "", "name:a/b#0" to "My app", "dark" to true, "length" to 25, "due:x" to 20_811L,
        "log:x" to setOf("1", "2\t3", ""), "none" to emptySet<String>(),
    )

    @Test fun `everything comes back as it was`() = assertEquals(saved, decodeBackup(encodeBackup(saved)))

    @Test fun `it survives an editor that changes line ends`() =
        assertEquals(saved, decodeBackup("\uFEFF" + encodeBackup(saved).replace("\n", "\r\n") + "\r\n"))

    @Test fun `other or damaged files are refused as a whole`() {
        assertNull(decodeBackup(""))
        assertNull(decodeBackup("hello\nworld"))
        assertNull(decodeBackup(encodeBackup(saved) + "\nint\tcount\tmany"))
        assertNull(decodeBackup(encodeBackup(saved) + "\nhalf a li"))
    }
}
