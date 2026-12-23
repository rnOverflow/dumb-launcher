package dev.dumblauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class AppListTest {
    private val maps = App("maps", "Maps")
    private val phone = App("phone", "phone")
    private val camera = App("camera", "Camera")
    private val gmaps = App("offline", "Offline Maps")
    private val all = listOf(phone, gmaps, maps, camera)

    @Test fun `moves down and up`() {
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("c", "a", "b"), listOf("a", "b", "c").moved(2, 0))
    }

    @Test fun `home keeps the chosen order and skips uninstalled apps`() =
        assertEquals(listOf(phone, camera), pickInOrder(all, listOf("phone", "gone", "camera")))

    @Test fun `list is A to Z ignoring case`() =
        assertEquals(listOf(camera, maps, gmaps, phone), searchApps(all, "", emptySet(), false))

    @Test fun `search puts names that start with the query first`() =
        assertEquals(listOf(maps, gmaps), searchApps(all, " map ", emptySet(), false))

    @Test fun `hidden apps only show when asked for`() {
        assertEquals(listOf(gmaps), searchApps(all, "maps", setOf("maps"), false))
        assertEquals(listOf(maps, gmaps), searchApps(all, "maps", setOf("maps"), true))
    }
}
