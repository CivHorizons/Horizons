package net.civhorizons.horizons.aegis.data

import net.civhorizons.horizons.aegis.data.FieldVisits.Area
import net.civhorizons.horizons.aegis.model.AegisKind
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class FieldVisitsTest {

    private val player = UUID.randomUUID()
    private val world = UUID.randomUUID()
    private val group = UUID.randomUUID()
    private val icenia = Area(group, AegisKind.FRONTIER)
    private val city = Area(group, AegisKind.CITADEL)
    private val rivals = Area(UUID.randomUUID(), AegisKind.FRONTIER)

    private val visits = FieldVisits(RETURN)

    private fun enter(vararg areas: Area, at: Long, world: UUID = this.world) =
        visits.update(player, world, areas.toSet(), at)

    @Test
    fun `walking in counts once, however long they stay`() {
        enter(at = 0)

        assertEquals(setOf(icenia), enter(icenia, at = 1))
        assertEquals(emptySet(), enter(icenia, at = 2))
        assertEquals(emptySet(), enter(icenia, at = RETURN * 5))
    }

    @Test
    fun `stepping out and back in doesn't count until they've been gone a while`() {
        enter(at = 0)
        enter(icenia, at = 1)

        enter(at = 2)
        assertEquals(emptySet(), enter(icenia, at = RETURN))
        enter(at = RETURN + 1)
        assertEquals(setOf(icenia), enter(icenia, at = RETURN * 2))
    }

    @Test
    fun `another group's overlapping field counts by itself`() {
        enter(at = 0)
        enter(icenia, at = 1)

        assertEquals(setOf(rivals), enter(icenia, rivals, at = 2))
        assertEquals(emptySet(), enter(icenia, at = 3))
    }

    @Test
    fun `fields they arrive in don't count, in each world`() {
        assertEquals(emptySet(), enter(icenia, at = 0))
        assertEquals(emptySet(), enter(rivals, at = 1, world = UUID.randomUUID()))
        assertEquals(emptySet(), enter(icenia, at = 2))
    }

    @Test
    fun `going from a Frontier into the same group's Citadel counts, but not going back out`() {
        enter(at = 0)

        assertEquals(setOf(icenia), enter(icenia, at = 1))
        assertEquals(setOf(city), enter(icenia, city, at = 2))
        assertEquals(emptySet(), enter(icenia, at = 3))
        assertEquals(emptySet(), enter(icenia, at = RETURN * 2))
        assertEquals(setOf(city), enter(icenia, city, at = RETURN * 2 + 1))
    }

    @Test
    fun `leaving a Citadel for a separate Frontier of the same group doesn't count`() {
        enter(at = 0)
        enter(city, at = 1)

        assertEquals(emptySet(), enter(icenia, at = 2))
    }

    private companion object {
        const val RETURN = 1_000L
    }
}
