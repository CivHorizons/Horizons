package net.civhorizons.horizons.aegis.model

import net.civhorizons.horizons.aegis.AegisConfig
import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.util.BlockPos
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AegisRulesTest {

    private val owner = UUID.randomUUID()
    private val stranger = UUID.randomUUID()
    private val group = defaultGroup("Keepers", owner, "Alice")
    private val center = BlockPos(0, 64, 0)

    private val citadel = AegisType(
        radius = 16, below = 0, above = AegisConfig.UNLIMITED, strength = 10f,
        stops = mapOf(AegisAction.PLACE to 1f), repairItem = "Stone", repairStrength = 3f,
    )
    private val vault = AegisType(radius = 4, below = 4, above = 4, strength = 10f)

    private fun aegis(damage: Float = 0f, createdAt: Long = 0L) =
        Aegis(UUID.randomUUID(), AegisKind.CITADEL, group.uuid, damage, createdAt)

    // Ten hours to mature, from a tenth of full strength
    private val young = AegisType(
        strength = 100f, stops = mapOf(AegisAction.PLACE to 1f), repairItem = "Stone", repairStrength = 10f,
        maturityHours = 10f, maturityStart = 0.1f,
    )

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
        assertFalse(AegisRules.stops(citadel, group, stranger, AegisAction.REINFORCE))
    }

    @Test
    fun `fields stop what no player is known to have caused, as if a stranger had`() {
        assertTrue(AegisRules.stops(citadel, group, null, AegisAction.PLACE))
        assertFalse(AegisRules.stops(citadel, group, null, AegisAction.REINFORCE))
    }

    @Test
    fun `everyone is told of a Frontier or Citadel, but only members of a Vault`() {
        assertTrue(AegisRules.isShownTo(AegisKind.FRONTIER, group, stranger))
        assertTrue(AegisRules.isShownTo(AegisKind.CITADEL, group, stranger))
        assertFalse(AegisRules.isShownTo(AegisKind.VAULT, group, stranger))
        assertTrue(AegisRules.isShownTo(AegisKind.VAULT, group, owner))
    }

    @Test
    fun `a field is down at zero strength or once its group is deleted`() {
        assertTrue(AegisRules.isUp(aegis(), citadel, group, NOW))
        assertFalse(AegisRules.isUp(aegis(10f), citadel, group, NOW))
        assertFalse(AegisRules.isUp(aegis(), citadel, null, NOW))
        assertFalse(AegisRules.isUp(aegis(), citadel, group.deepCopy().apply { deleted = true }, NOW))
    }

    @Test
    fun `wear takes the action's cost and reports when the field goes down`() {
        val aegis = aegis(8f)

        assertFalse(AegisRules.wear(aegis, citadel, AegisAction.PLACE, NOW))
        assertEquals(1f, AegisRules.strength(aegis, citadel, NOW))
        assertTrue(AegisRules.wear(aegis, citadel, AegisAction.PLACE, NOW))
        assertEquals(0f, AegisRules.strength(aegis, citadel, NOW))
        assertFalse(AegisRules.wear(aegis, citadel, AegisAction.PLACE, NOW))
        assertEquals(0f, AegisRules.strength(aegis, citadel, NOW))
    }

    @Test
    fun `a field cools down after taking wear, and only after`() {
        val aegis = aegis()
        val cooldown = (citadel.wearCooldownSeconds * 1000).toLong()

        assertFalse(AegisRules.coolingDown(aegis, citadel, NOW))
        AegisRules.wear(aegis, citadel, AegisAction.PLACE, NOW)
        assertTrue(AegisRules.coolingDown(aegis, citadel, NOW + cooldown - 1))
        assertFalse(AegisRules.coolingDown(aegis, citadel, NOW + cooldown))
    }

    @Test
    fun `a field that is down takes no wear and doesn't cool down`() {
        val aegis = aegis(10f)

        AegisRules.wear(aegis, citadel, AegisAction.PLACE, NOW)
        assertFalse(AegisRules.coolingDown(aegis, citadel, NOW))
    }

    @Test
    fun `repairs cost whole items and stop at full strength`() {
        val aegis = aegis(10f)

        assertEquals(4, AegisRules.repairCost(aegis, citadel, NOW))
        AegisRules.repair(aegis, citadel, 2, NOW)
        assertEquals(6f, AegisRules.strength(aegis, citadel, NOW))
        AegisRules.repair(aegis, citadel, 5, NOW)
        assertEquals(10f, AegisRules.strength(aegis, citadel, NOW))
        assertEquals(0, AegisRules.repairCost(aegis, citadel, NOW))
    }

    @Test
    fun `a type without a repair item can't be repaired`() {
        assertNull(AegisRules.repairCost(aegis(10f), vault, NOW))
    }

    @Test
    fun `a new field starts weak and grows to full strength over its maturity`() {
        val aegis = aegis(createdAt = NOW)

        assertEquals(10f, AegisRules.strength(aegis, young, NOW), TOLERANCE)
        assertEquals(55f, AegisRules.strength(aegis, young, NOW + 5 * HOUR), TOLERANCE)
        assertEquals(100f, AegisRules.strength(aegis, young, NOW + 10 * HOUR), TOLERANCE)
        assertEquals(100f, AegisRules.strength(aegis, young, NOW + 50 * HOUR), TOLERANCE)
    }

    @Test
    fun `a type without a maturity starts at full strength`() {
        assertEquals(10f, AegisRules.strength(aegis(createdAt = NOW), citadel, NOW), TOLERANCE)
    }

    @Test
    fun `a worn young field keeps growing, with the wear taken off`() {
        val aegis = aegis(createdAt = NOW)

        AegisRules.wear(aegis, young, AegisAction.PLACE, NOW)
        assertEquals(9f, AegisRules.strength(aegis, young, NOW), TOLERANCE)
        assertEquals(99f, AegisRules.strength(aegis, young, NOW + 10 * HOUR), TOLERANCE)
    }

    @Test
    fun `a young field worn to nothing stays down as it grows, until repaired`() {
        val aegis = aegis(9f, createdAt = NOW)

        assertTrue(AegisRules.wear(aegis, young, AegisAction.PLACE, NOW))
        assertEquals(0f, AegisRules.strength(aegis, young, NOW + 10 * HOUR), TOLERANCE)
        AegisRules.repair(aegis, young, 1, NOW)
        assertEquals(10f, AegisRules.strength(aegis, young, NOW), TOLERANCE)
        assertEquals(100f, AegisRules.strength(aegis, young, NOW + 10 * HOUR), TOLERANCE)
    }

    @Test
    fun `a young field is repaired only up to what it has grown to`() {
        val aegis = aegis(10f, createdAt = NOW)

        assertEquals(1, AegisRules.repairCost(aegis, young, NOW))
        AegisRules.repair(aegis, young, 5, NOW)
        assertEquals(10f, AegisRules.strength(aegis, young, NOW), TOLERANCE)
        assertEquals(0, AegisRules.repairCost(aegis, young, NOW))
    }

    private companion object {
        const val NOW = 1_000_000_000L
        const val HOUR = 3_600_000L
        const val TOLERANCE = 0.001f
    }
}
