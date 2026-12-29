package net.civhorizons.horizons.aegis.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClaimLabelTest {

    private val font = LabelFont.load()
    private val frontier = ClaimArea(-64, -64, 64, 64)

    private fun place(vararg shapes: Pair<String, ClaimArea>) =
        ClaimLabel.place(shapes.map { (name, area) -> ClaimShape(name, setOf(area)) }, font)

    @Test
    fun `a name stays inside its land`() {
        listOf("A", "Icenia", "Icenia/Vault/Doors", "W".repeat(32)).forEach { name ->
            val area = place(name to frontier).single().area
            assertTrue(frontier.contains(area.minX, area.minZ) && frontier.contains(area.maxX, area.maxZ), name)
        }
    }

    @Test
    fun `more land never makes a name smaller`() {
        val alone = place("Icenia" to frontier).single().area
        val merged = ClaimShape("Icenia", setOf(frontier, ClaimArea(40, -30, 168, 98)))
        assertTrue(ClaimLabel.place(listOf(merged), font).single().area.depth >= alone.depth)
    }

    @Test
    fun `a name too long to read loses the groups above it first, then its start`() {
        assertEquals("Doors", place("${"W".repeat(32)}/${"M".repeat(32)}/Doors" to frontier).single().text)
        val text = place("Icenia/${"W".repeat(29)}End" to ClaimArea(0, 0, 60, 60)).single().text
        assertTrue(text.startsWith("…W") && text.endsWith("End"), text)
    }

    @Test
    fun `names of land that overlaps don't cover each other`() {
        val (first, second) = place("Icenia" to frontier, "Icenia/Vault" to frontier)
        assertFalse(first.area.overlaps(second.area))
    }

    @Test
    fun `land too small for a name has none`() {
        assertEquals(emptyList(), place("Icenia" to ClaimArea(0, 0, 4, 4)))
    }
}
