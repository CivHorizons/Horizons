package net.civhorizons.horizons.world.listener

import com.hypixel.hytale.server.core.universe.Universe
import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldModule
import net.civhorizons.horizons.world.spawn.RandomSpawnProvider
import net.civhorizons.horizons.world.spawn.SpawnAreaMarker

class RandomSpawnListener(private val config: WorldConfig) {

    fun onWorldStart(event: StartWorldEvent) {
        val world = event.world
        if (world !== Universe.get().defaultWorld) return

        if (config.randomSpawnEnabled) {
            val radius = spawnRadius()
            world.worldConfig.spawnProvider = RandomSpawnProvider(radius)
            world.worldMapManager.addMarkerProvider(SpawnAreaMarker.KEY, SpawnAreaMarker)
            WorldModule.LOGGER.atInfo()
                .log("Players spawn within $radius blocks of 0,0 in ${world.name}")
        } else if (world.worldConfig.spawnProvider is RandomSpawnProvider) {
            // Reset saved value if disabled
            world.worldConfig.spawnProvider = null
        }
    }

    // Never outside the border
    private fun spawnRadius(): Int {
        val furthest = if (config.borderEnabled) config.borderRadius else Int.MAX_VALUE
        return config.spawnRadius.coerceAtMost(furthest).coerceAtLeast(0)
    }
}
