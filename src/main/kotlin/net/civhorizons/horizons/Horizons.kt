package net.civhorizons.horizons

import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.Constants
import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.plugin.JavaPlugin
import com.hypixel.hytale.server.core.plugin.JavaPluginInit
import net.civhorizons.horizons.chat.ChatModule
import net.civhorizons.horizons.database.DatabaseConfig
import net.civhorizons.horizons.database.DatabaseModule
import net.civhorizons.horizons.groups.GroupsConfig
import net.civhorizons.horizons.groups.GroupsModule
import net.civhorizons.horizons.menu.MenuModule
import net.civhorizons.horizons.menu.sandbox.SandboxPage
import net.civhorizons.horizons.reinforcement.ReinforcementConfig
import net.civhorizons.horizons.reinforcement.ReinforcementModule
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldModule

class Horizons(init: JavaPluginInit) : JavaPlugin(init) {

    // Created first so the other modules can register their tabs during setup
    val menuModule = MenuModule()
    // Set up before every module that stores data
    val databaseModule = DatabaseModule(withConfig("Config/Database", DatabaseConfig.CODEC))
    val groupsModule = GroupsModule(this, withConfig("Config/Groups", GroupsConfig.CODEC))
    val reinforcementModule = ReinforcementModule(this, withConfig("Config/Reinforcement", ReinforcementConfig.CODEC))
    val worldModule = WorldModule(this, withConfig("Config/World", WorldConfig.CODEC))
    val chatModule = ChatModule(this)

    init {
        instance = this
    }

    override fun setup() {
        LOGGER.atInfo().log("Horizons is starting...")

        databaseModule.setup()
        groupsModule.setup()
        reinforcementModule.setup()
        worldModule.setup()
        chatModule.setup()

        // Dummy tab for trying out the menu; remove before release
        SandboxPage.register(menuModule)
    }

    override fun shutdown() {
        reinforcementModule.shutdown()
        // Save what the worlds changed before the pool closes
        databaseModule.shutdown()
    }

    companion object {
        val LOGGER = HytaleLogger.get("Horizons")

        lateinit var instance: Horizons
            private set
    }
}
