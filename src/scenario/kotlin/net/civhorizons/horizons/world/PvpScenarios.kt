package net.civhorizons.horizons.world

import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import kotlin.time.Duration.Companion.seconds

/**
 * Players hurting each other.
 */
@Scenarios
class PvpScenarios : ScenarioSuite {

    @Scenario
    fun `PvP is on in the default world`() = scenario {
        expect("PvP is on in the default world") {
            val default = Universe.get().defaultWorld ?: fail("There is no default world")
            if (!default.worldConfig.isPvpEnabled) fail("PvP is off in ${default.name}")
        }
    }

    @Scenario
    fun `a world saved with PvP off loads with it on`() = scenario {
        val universe = Universe.get()
        val name = uniqueName("pvp")
        onCleanUp { universe.getWorld(name)?.let { universe.removeWorld(name) } }

        val loaded = action("load a world that has PvP off") {
            val path = universe.validateWorldPath(name)
            universe.worldConfigProvider.load(path, name).thenCompose { config ->
                config.worldGenProvider = FlatWorldGenProvider()
                config.isPvpEnabled = false
                config.isDeleteOnUniverseStart = true
                config.isDeleteOnRemove = true
                universe.makeWorld(name, path, config)
            }.await(60.seconds)
        }
        expect("PvP is on in it") {
            if (!loaded.worldConfig.isPvpEnabled) fail("PvP is off in ${loaded.name}")
        }
    }
}
