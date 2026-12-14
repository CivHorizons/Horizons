package net.civhorizons.horizons.world

import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent
import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.world.event.OriginSpawnListener
import net.civhorizons.horizons.world.system.WorldBorderSystem

class WorldModule(val horizons: Horizons, private val configHandle: Config<WorldConfig>) {

    val config: WorldConfig get() = configHandle.get()

    fun setup() {
        LOGGER.atInfo().log("World module starting...")

        configHandle.save()

        horizons.entityStoreRegistry.registerSystem(WorldBorderSystem { config })

        if (config.spawnAtOrigin) {
            horizons.eventRegistry.registerGlobal(StartWorldEvent::class.java) {
                OriginSpawnListener().onWorldStart(it)
            }
        }
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("WorldModule")
    }
}
