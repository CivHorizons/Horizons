package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.reinforcement.component.BlockPos
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AegisRulesTest {

    private val owner = UUID.randomUUID()
    private val stranger = UUID.randomUUID()
    private val group = Group.createDefault("Keepers", owner, "Alice")
    private val center = BlockPos(0, 64, 0)

    private val citadel = AegisType(
        radius = 16, below = 0, above = AegisConfig.UNLIMITED, strength = 10f,
        stops = mapOf(AegisAction.PLACE to 1f), repairItem = "Stone", repairStrength = 3f,
    )
    private val vault = AegisType(radius = 4, below = 4, above = 4, strength = 10f)

    private fun aegis(strength: Float = 10f) = Aegis(UUID.randomUUID(), AegisKind.CITADEL, group.uuid, strength, 0L)

    @Test
    fun `a column field reaches the sky but not below its block`() {
        assertTrue(AegisRules.contains(center, citadel, 16, 64, -16))
        assertTrue(AegisRules.contains(center, citadel, 0, 10_000, 0))
        assertFalse(AegisRules.contains(center, citadel, 0, 63, 0))
        assertFalse(AegisRules.contains(center, citadel, 17, 64, 0))
    }

    @Test
    fun `a box field stops at its depth and height`() {
        assertTrue(AegisRules.contains(center, vault, 4, 60, -4))
        assertTrue(AegisRules.contains(center, vault, 0, 68, 0))
        assertFalse(AegisRules.contains(center, vault, 0, 59, 0))
        assertFalse(AegisRules.contains(center, vault, 0, 69, 0))
    }

    @Test
    fun `fields stop strangers but never members, and only what their type stops`() {
        assertTrue(AegisRules.stops(citadel, group, stranger, AegisAction.PLACE))
        assertFalse(AegisRules.stops(citadel, group, owner, AegisAction.PLACE))
        assertFalse(AegisRules.stops(citadel, group, stranger, AegisAction.BREAK))
    }

    @Test
    fun `a field is down at zero strength or once its group is deleted`() {
        assertTrue(AegisRules.isUp(aegis(), citadel, group))
        assertFalse(AegisRules.isUp(aegis(0f), citadel, group))
        assertFalse(AegisRules.isUp(aegis(), citadel, null))
        assertFalse(AegisRules.isUp(aegis(), citadel, group.deepCopy().apply { deleted = true }))
    }

    @Test
    fun `wear takes the action's cost and reports when the field goes down`() {
        val aegis = aegis(2f)

        assertFalse(AegisRules.wear(aegis, citadel, AegisAction.PLACE))
        assertEquals(1f, aegis.strength)
        assertTrue(AegisRules.wear(aegis, citadel, AegisAction.PLACE))
        assertEquals(0f, aegis.strength)
        assertFalse(AegisRules.wear(aegis, citadel, AegisAction.PLACE))
        assertEquals(0f, aegis.strength)
    }

    @Test
    fun `strength is capped when the config lowers a type's strength`() {
        assertEquals(10f, AegisRules.strength(aegis(500f), citadel))
    }

    @Test
    fun `repairs cost whole items and stop at full strength`() {
        val aegis = aegis(0f)

        assertEquals(4, AegisRules.repairCost(aegis, citadel))
        AegisRules.repair(aegis, citadel, 2)
        assertEquals(6f, aegis.strength)
        AegisRules.repair(aegis, citadel, 5)
        assertEquals(10f, aegis.strength)
        assertEquals(0, AegisRules.repairCost(aegis, citadel))
    }

    @Test
    fun `a type without a repair item can't be repaired`() {
        assertNull(AegisRules.repairCost(aegis(0f), vault))
    }
}
