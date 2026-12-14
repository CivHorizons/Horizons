package net.civhorizons.horizons

import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.Constants
import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.plugin.JavaPlugin
import com.hypixel.hytale.server.core.plugin.JavaPluginInit
import net.civhorizons.horizons.groups.GroupsConfig
import net.civhorizons.horizons.groups.GroupsModule
import net.civhorizons.horizons.reinforcement.ReinforcementConfig
import net.civhorizons.horizons.reinforcement.ReinforcementModule
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldModule

class Horizons(init: JavaPluginInit) : JavaPlugin(init) {

    val groupsModule = GroupsModule(this, withConfig("Config/Groups", GroupsConfig.CODEC))
    val reinforcementModule = ReinforcementModule(this, withConfig("Config/Reinforcement", ReinforcementConfig.CODEC))
    val worldModule = WorldModule(this, withConfig("Config/World", WorldConfig.CODEC))

    init {
        instance = this
    }

    override fun setup() {
        LOGGER.atInfo().log("Horizons is starting...")

        groupsModule.setup()
        reinforcementModule.setup()
        worldModule.setup()
    }

    companion object {
        val LOGGER = HytaleLogger.get("Horizons")

        lateinit var instance: Horizons
            private set
    }
}
