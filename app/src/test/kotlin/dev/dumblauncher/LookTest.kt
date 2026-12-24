package dev.dumblauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @Test fun `text can be read on every colour of the wheel, light and dark`() {
        for (dark in listOf(true, false)) for (hue in 0 until 360 step 5) for (strength in 0..20) {
            val look = Look(dark, hue.toFloat(), strength / 20f)
            val colors = Palette(look)
            assertTrue("$look text", contrast(colors.text, colors.back) >= 7)
            assertTrue("$look soft", contrast(colors.soft, colors.back) >= 4.5)
            assertTrue("$look accent", contrast(colors.accent, colors.back) >= 4.5)
        }
    }

    @Test fun `plain dark is still black with light text`() {
        assertEquals(0xFF000000.toInt(), Palette(Look()).back)
        assertEquals(0xFFEDEBE6.toInt(), Palette(Look()).text)
    }

    @Test fun `colours convert`() {
        assertEquals(0xFFFF0000.toInt(), hsv(0f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), hsv(120f, 1f, 1f))
        assertEquals(0xFF0000FF.toInt(), hsv(240f, 1f, 1f))
        assertEquals(0xFFFFFFFF.toInt(), hsv(200f, 0f, 1f))
        assertEquals(21.0, contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test fun `a look survives saving`() =
        Look(false, 212.5f, 0.4f, serif = true).let { assertEquals(it, Look.decode(it.encode())) }

    @Test fun `a look saved by an older version still opens`() =
        assertEquals(Look(false, 212.5f, 0.4f, serif = false), Look.decode("false|212.5|0.4"))

    @Test fun `the day has four parts and night lasts past midnight`() = assertEquals(
        listOf(DayPart.NIGHT, DayPart.NIGHT, DayPart.MORNING, DayPart.AFTERNOON, DayPart.EVENING, DayPart.NIGHT),
        listOf(0, 4, 5, 12, 20, 21).map(DayPart::at),
    )

    @Test fun `only standing on its long edge is sideways`() {
        assertTrue(isSideways(9.8f, 0f))
        assertTrue(isSideways(-8f, 2f))
        assertFalse(isSideways(0f, 9.8f)) // Upright.
        assertFalse(isSideways(0.2f, 0.1f)) // Flat on a table.
        assertTrue(isUpright(0.5f, 9.5f))
    }
}
