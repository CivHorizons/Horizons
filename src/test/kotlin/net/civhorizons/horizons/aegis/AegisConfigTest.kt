package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.aegis.model.AegisAction
import net.civhorizons.horizons.aegis.model.AegisKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AegisConfigTest {

    @Test
    fun `each kind's settings read back as written`() {
        val config = AegisConfig(
            vault = AegisType(
                radius = 8, below = AegisConfig.UNLIMITED, above = 12, strength = 40f,
                stops = mapOf(AegisAction.PLACE to 1f, AegisAction.REINFORCE to 3f), repairItem = "Stone",
                repairStrength = 2f, maturityHours = 12f, maturityStart = 0.25f, wearCooldownSeconds = 3f,
            ),
        )

        val read = AegisConfig.CODEC.decode(AegisConfig.CODEC.encode(config))!!
        val vault = read.type(AegisKind.VAULT)

        assertEquals(listOf(8, AegisConfig.UNLIMITED, 12), listOf(vault.radius, vault.below, vault.above))
        assertEquals(40f, vault.strength)
        assertEquals(mapOf(AegisAction.PLACE to 1f, AegisAction.REINFORCE to 3f), vault.stops)
        assertEquals("Stone", vault.repairItem)
        assertEquals(2f, vault.repairStrength)
        assertEquals(listOf(12f, 0.25f), listOf(vault.maturityHours, vault.maturityStart))
        assertEquals(3f, vault.wearCooldownSeconds)
        assertEquals(AegisConfig.defaultCitadel().radius, read.type(AegisKind.CITADEL).radius)
    }

    @Test
    fun `blocks map to their kind`() {
        assertEquals(AegisKind.VAULT, AegisKind.ofBlock("Horizons_Aegis_Vault"))
        assertNull(AegisKind.ofBlock("Rock_Stone"))
        assertNull(AegisKind.ofBlock(null))
    }
}
