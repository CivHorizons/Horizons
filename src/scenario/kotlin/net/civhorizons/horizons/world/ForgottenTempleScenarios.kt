package net.civhorizons.horizons.world

import com.hypixel.hytale.builtin.adventure.worldevents.WorldEventsWorldConfig
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.Universe
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Forgotten Temple and the goblin breaches that lead to it.
 */
@Scenarios
class ForgottenTempleScenarios : ScenarioSuite {

    @Scenario
    fun `world events are off in the default world and in new worlds`() = scenario {
        expect("world events are off in the default world") {
            val default = Universe.get().defaultWorld ?: fail("There is no default world")
            if (WorldEventsWorldConfig.isEnabled(default)) fail("World events are on in ${default.name}")
        }
        expect("world events are off in the scenario world") {
            if (WorldEventsWorldConfig.isEnabled(world)) fail("World events are on in ${world.name}")
        }
    }

    @Scenario
    fun `the Forgotten Temple gateway teleports no one`() = scenario {
        expect("the gateway block has no interactions") {
            val gateway = BlockType.getAssetMap().getAsset(GATEWAY) ?: fail("$GATEWAY is not loaded")
            if (gateway.interactions.isNotEmpty()) fail("$GATEWAY still has ${gateway.interactions.keys}")
        }
    }

    companion object {
        private const val GATEWAY = "Forgotten_Temple_Portal_Enter"
    }
}
