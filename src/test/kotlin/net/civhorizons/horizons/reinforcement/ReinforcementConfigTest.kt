package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.reinforcement.ReinforcementConfig.MaterialConfig
import kotlin.test.Test
import kotlin.test.assertEquals

class ReinforcementConfigTest {

    @Test
    fun `default materials keep their built-in color when the config leaves it out`() {
        // As loaded from a config file written before particle colors existed
        val config = ReinforcementConfig(materials = mapOf(ReinforcementConfig.FORTIFIED to MaterialConfig(600f)))

        assertEquals("#ffd35c", config.particleColor(ReinforcementConfig.FORTIFIED))
    }

    @Test
    fun `configured colors win`() {
        val config = ReinforcementConfig(
            materials = mapOf(ReinforcementConfig.BASIC to MaterialConfig(25f, particleColor = "#123456")),
        )

        assertEquals("#123456", config.particleColor(ReinforcementConfig.BASIC))
    }

    @Test
    fun `custom materials default to white`() {
        val config = ReinforcementConfig(materials = mapOf("Custom_Item" to MaterialConfig(10f)))

        assertEquals(ReinforcementConfig.DEFAULT_PARTICLE_COLOR, config.particleColor("Custom_Item"))
    }
}
