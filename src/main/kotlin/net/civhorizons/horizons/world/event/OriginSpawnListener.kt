package net.civhorizons.horizons.world.event

import com.hypixel.hytale.math.vector.Transform
import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent
import com.hypixel.hytale.server.core.universe.world.spawn.FitToHeightMapSpawnProvider
import com.hypixel.hytale.server.core.universe.world.spawn.GlobalSpawnProvider
import net.civhorizons.horizons.world.WorldModule

/**
 * Temp! Spawn everyone at 0,0
 */
class OriginSpawnListener {

    fun onWorldStart(event: StartWorldEvent) {
        val world = event.world
        val origin = Transform(ORIGIN_CENTER, FIT_TO_GROUND, ORIGIN_CENTER)
        world.worldConfig.spawnProvider = FitToHeightMapSpawnProvider(GlobalSpawnProvider(origin))

        WorldModule.LOGGER.atInfo().log("Spawn for world ${world.name} set to 0,0")
    }

    companion object {
        // Center of block
        private const val ORIGIN_CENTER = 0.5
        private const val FIT_TO_GROUND = Int.MIN_VALUE.toDouble()
    }
}
