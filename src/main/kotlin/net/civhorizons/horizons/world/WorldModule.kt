package net.civhorizons.horizons.world

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.universe.world.events.StartWorldEvent
import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.world.event.OriginSpawnListener
import net.civhorizons.horizons.world.system.WorldBorderSystem
import net.civhorizons.horizons.world.system.WorldBorderVisualSystem

class WorldModule(val horizons: Horizons, private val configHandle: Config<WorldConfig>) {

    val config: WorldConfig get() = configHandle.get()

    fun setup() {
        LOGGER.atInfo().log("World module starting...")

        configHandle.save()

        val borderSystem = WorldBorderSystem { config }
        horizons.entityStoreRegistry.registerSystem(borderSystem)

        val borderVisualSystem = WorldBorderVisualSystem { config }
        horizons.entityStoreRegistry.registerSystem(borderVisualSystem)

        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            borderSystem.forget(it.playerRef.uuid)
            borderVisualSystem.forget(it.playerRef.uuid)
        }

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
