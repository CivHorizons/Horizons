package net.civhorizons.horizons.world

import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.Horizons

class WorldModule(val horizons: Horizons, private val configHandle: Config<WorldConfig>) {

    val config: WorldConfig get() = configHandle.get()

    fun setup() {
        LOGGER.atInfo().log("World module starting...")

        configHandle.save()

        LOGGER.atInfo().log("Border radius: ${config.borderRadius}")
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("WorldModule")
    }
}
