package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.Protection
import net.civhorizons.horizons.util.BlockPos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlockReinforcementSectionTest {

    private fun reinforcement(health: Float) = BlockReinforcement(health = health, maxHealth = 100f)

    private fun BlockReinforcementSection.cracked(): List<BlockReinforcement?> =
        buildList { retainCracks { _, reinforcement -> add(reinforcement) } }

    @Test
    fun `only damaged reinforcements have cracks`() {
        val section = BlockReinforcementSection()
        section.put(1, 2, 3, reinforcement(100f))
        assertFalse(section.hasCracks)

        val damaged = reinforcement(40f)
        section.put(4, 5, 6, damaged)
        assertEquals(listOf<BlockReinforcement?>(damaged), section.cracked())
    }

    @Test
    fun `loaded reinforcements that are damaged have cracks`() {
        val section = BlockReinforcementSection()
        val damaged = reinforcement(40f)
        section.fill(mapOf(BlockPos(1, 2, 3) to reinforcement(100f), BlockPos(4, 5, 6) to damaged))

        assertEquals(listOf<BlockReinforcement?>(damaged), section.cracked())
    }

    @Test
    fun `cracks are kept after the reinforcement goes, until they are cleaned up`() {
        val section = BlockReinforcementSection()
        section.put(1, 2, 3, reinforcement(100f))
        section.markCracked(1, 2, 3)
        section.remove(1, 2, 3)
        assertEquals(listOf<BlockReinforcement?>(null), section.cracked())

        section.retainCracks { _, _ -> false }
        assertFalse(section.hasCracks)
    }

    @Test
    fun `cracks are kept after the reinforcement is restored, until they are cleaned up`() {
        val section = BlockReinforcementSection()
        section.put(1, 2, 3, reinforcement(40f))
        val restored = reinforcement(100f)
        section.put(1, 2, 3, restored)

        assertEquals(listOf<BlockReinforcement?>(restored), section.cracked())
    }

    @Test
    fun `a clone has its own cracks`() {
        val section = BlockReinforcementSection()
        section.put(1, 2, 3, reinforcement(40f))
        val copy = section.clone()
        section.retainCracks { _, _ -> false }

        assertTrue(copy.hasCracks)
    }

    @Test
    fun `every block might be reinforced until the section loads`() {
        val section = BlockReinforcementSection()
        assertEquals(Protection.LOADING, section.protectionOf(1, 2, 3))

        section.fill(mapOf(BlockPos(1, 2, 3) to reinforcement(100f)))
        assertEquals(Protection.REINFORCED, section.protectionOf(1, 2, 3))
        assertEquals(Protection.NONE, section.protectionOf(4, 5, 6))
    }

    @Test
    fun `a block is protected exactly while it's reinforced`() {
        val section = BlockReinforcementSection()
        section.fill(emptyMap())
        section.put(1, 2, 3, reinforcement(100f))
        assertEquals(Protection.REINFORCED, section.protectionOf(1, 2, 3))

        section.remove(1, 2, 3)
        assertEquals(Protection.NONE, section.protectionOf(1, 2, 3))
    }
}
