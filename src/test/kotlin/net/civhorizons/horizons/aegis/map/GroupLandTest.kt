package net.civhorizons.horizons.aegis.map

import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals

class GroupLandTest {

    private val frontier = ClaimArea(0, 0, 100, 100)
    private val overlapping = ClaimArea(80, 50, 180, 150)
    private val citadel = ClaimArea(40, 40, 60, 60)

    private fun land(path: String, frontiers: Set<ClaimArea> = emptySet(), citadels: Set<ClaimArea> = emptySet()) =
        GroupLand(path, frontiers, citadels)

    private fun shapes(vararg lands: GroupLand) = GroupLand.shapes(lands.toList())

    /**
     * Check that [shapes] hold exactly the blocks of [land] that aren't in [without].
     */
    private fun assertLand(shapes: List<ClaimShape>, land: ClaimArea, vararg without: ClaimArea) {
        for (x in land.minX - 5..land.maxX + 5) for (z in land.minZ - 5..land.maxZ + 5) {
            val expected = land.contains(x, z) && without.none { it.contains(x, z) }
            assertEquals(expected, shapes.any { it.contains(x, z) }, "$x, $z")
        }
    }

    @Test
    fun `a subgroup's Frontier or Citadel is taken out of the Frontiers above it`() {
        val (top, sub, deep) = shapes(
            land("Icenia", setOf(frontier)),
            land("Icenia/Harbour", setOf(overlapping)),
            land("Icenia/Keep/Doors", citadels = setOf(citadel)),
        )
        assertLand(top, frontier, overlapping, citadel)
        assertEquals(1, top.size)
        assertLand(sub, overlapping)
        assertLand(deep, citadel)
    }

    @Test
    fun `groups that aren't above one another overlap`() {
        listOf("Rivals", "Icenian", "Icenia2/Harbour").forEach { other ->
            val rival = land(other, setOf(overlapping), setOf(citadel))
            val (first, second) = shapes(land("Icenia", setOf(frontier)), rival)
            assertLand(first, frontier)
            assertLand(second.filter { it.contains(overlapping.minX, overlapping.minZ) }, overlapping)
        }
        val (one, _) = shapes(land("Icenia/A", setOf(frontier)), land("Icenia/B", setOf(overlapping)))
        assertLand(one, frontier)
    }

    @Test
    fun `a group's own Citadel is part of its Frontier's shape`() {
        assertEquals(1, shapes(land("Icenia", setOf(frontier), setOf(citadel))).single().size)
    }

    @Test
    fun `a group's Citadel stays whole inside a subgroup's Frontier`() {
        val (top) = shapes(land("Icenia", setOf(citadel), setOf(citadel)), land("Icenia/Harbour", setOf(frontier)))
        assertLand(top, citadel)
    }

    @Test
    fun `land cut in two is two shapes, and land wholly taken is none`() {
        val across = ClaimArea(-10, 40, 110, 60)
        assertEquals(2, shapes(land("Icenia", setOf(frontier)), land("Icenia/Road", setOf(across))).first().size)
        assertEquals(0, shapes(land("Icenia", setOf(citadel)), land("Icenia/Harbour", setOf(frontier))).first().size)
    }

    @Test
    fun `hundreds of overlapping fields and cutouts are quick`() {
        val frontiers = List(200) { ClaimArea.around(it * 3, it * 7 % 401, 64) }.toSet()
        val citadels = List(200) { ClaimArea.around(it * 11 % 601, it * 13 % 397, 16) }.toSet()
        assertTimeoutPreemptively(Duration.ofSeconds(2)) {
            shapes(land("Icenia", frontiers), land("Icenia/Keep", citadels = citadels))
        }
    }
}
