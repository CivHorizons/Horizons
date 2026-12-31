package net.civhorizons.horizons.aegis.data

import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.util.BlockKey
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AegisIndexTest {

    private val world = UUID.randomUUID()
    private val index = AegisIndex()

    private fun aegis() = Aegis(UUID.randomUUID(), AegisKind.FRONTIER, UUID.randomUUID(), 10f, 0L)

    @Test
    fun `a field is found from every column it reaches, and no others`() {
        val key = BlockKey(world, 0, 64, 0)
        index.put(key, aegis(), 40)

        assertEquals(listOf(key), index.near(world, 40, -40).map { it.key })
        assertEquals(listOf(key), index.near(world, -33, 20).map { it.key })
        assertTrue(index.near(world, 100, 0).isEmpty())
        assertTrue(index.near(UUID.randomUUID(), 0, 0).isEmpty())
    }

    @Test
    fun `replacing or removing an Aegis takes its old field away`() {
        val key = BlockKey(world, 0, 64, 0)
        index.put(key, aegis(), 64)
        val smaller = aegis()
        index.put(key, smaller, 4)

        assertTrue(index.near(world, 64, 0).isEmpty())
        assertEquals(smaller, index.near(world, 0, 0).single().aegis)
        assertEquals(1, index.size)

        index.remove(key)
        assertNull(index[key])
        assertTrue(index.near(world, 0, 0).isEmpty())
    }

    @Test
    fun `removing a world takes only its own fields away`() {
        val otherWorld = UUID.randomUUID()
        val group = UUID.randomUUID()
        val kept = BlockKey(otherWorld, 0, 64, 0)
        listOf(BlockKey(world, 0, 64, 0), BlockKey(world, 500, 64, 0), kept)
            .forEach { index.put(it, aegis().copy(group = group), 4) }

        index.removeWorld(world)

        assertTrue(index.near(world, 0, 0).isEmpty())
        assertEquals(listOf(kept), index.ofGroups(setOf(group)).map { it.key })
        assertEquals(listOf(kept), index.near(otherWorld, 0, 0).map { it.key })
    }

    @Test
    fun `fields that were looked up stay the same while others change`() {
        val key = BlockKey(world, 0, 64, 0)
        index.put(key, aegis(), 4)
        val found = index.near(world, 0, 0)

        index.put(BlockKey(world, 1, 64, 0), aegis(), 4)
        index.remove(key)
        assertEquals(listOf(key), found.map { it.key })
        assertEquals(1, index.near(world, 0, 0).size)
    }
}
