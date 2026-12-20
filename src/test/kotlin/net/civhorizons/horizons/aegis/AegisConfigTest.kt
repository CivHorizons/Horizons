package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AegisConfigTest {

    @Test
    fun `a type written to config reads back the same`() {
        val config = AegisConfig(
            types = mapOf(
                "Outpost" to AegisType(
                    block = "Custom_Outpost", radius = 8, below = AegisConfig.UNLIMITED, above = 12, strength = 40f,
                    stops = mapOf(AegisAction.PLACE to 1f, AegisAction.BREAK to 3f), repairItem = "Stone",
                    repairStrength = 2f,
                ),
            ),
        )

        val read = AegisConfig.CODEC.decode(AegisConfig.CODEC.encode(config))!!.types.getValue("Outpost")

        assertEquals("Custom_Outpost", read.block)
        assertEquals(listOf(8, AegisConfig.UNLIMITED, 12), listOf(read.radius, read.below, read.above))
        assertEquals(40f, read.strength)
        assertEquals(mapOf(AegisAction.PLACE to 1f, AegisAction.BREAK to 3f), read.stops)
        assertEquals("Stone", read.repairItem)
        assertEquals(2f, read.repairStrength)
    }

    @Test
    fun `blocks map to their type`() {
        val config = AegisConfig()

        assertEquals(AegisConfig.VAULT, config.typeOfBlock("Horizons_Aegis_Vault")?.first)
        assertNull(config.typeOfBlock("Rock_Stone"))
        assertNull(config.typeOfBlock(null))
    }
}
