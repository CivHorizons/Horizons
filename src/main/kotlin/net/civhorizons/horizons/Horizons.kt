package net.civhorizons.horizons

import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.Constants
import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ShutdownReason
import com.hypixel.hytale.server.core.plugin.JavaPlugin
import com.hypixel.hytale.server.core.plugin.JavaPluginInit
import net.civhorizons.horizons.aegis.AegisConfig
import net.civhorizons.horizons.aegis.AegisModule
import net.civhorizons.horizons.chat.ChatConfig
import net.civhorizons.horizons.chat.ChatModule
import net.civhorizons.horizons.database.DatabaseConfig
import net.civhorizons.horizons.database.DatabaseModule
import net.civhorizons.horizons.groups.GroupsConfig
import net.civhorizons.horizons.groups.GroupsModule
import net.civhorizons.horizons.menu.MenuModule
import net.civhorizons.horizons.metrics.MetricsConfig
import net.civhorizons.horizons.metrics.MetricsModule
import net.civhorizons.horizons.player.PlayerModule
import net.civhorizons.horizons.reinforcement.ReinforcementConfig
import net.civhorizons.horizons.reinforcement.ReinforcementModule
import net.civhorizons.horizons.surveillance.SurveillanceConfig
import net.civhorizons.horizons.surveillance.SurveillanceModule
import net.civhorizons.horizons.welcome.WelcomeConfig
import net.civhorizons.horizons.welcome.WelcomeModule
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldModule

class Horizons(init: JavaPluginInit) : JavaPlugin(init) {

    // Early runs. These modules MUST be created first, for others to use them and to run critical setup
    val metricsModule = MetricsModule(this, withConfig("Config/Metrics", MetricsConfig.CODEC))
    val menuModule = MenuModule(this)
    val databaseModule = DatabaseModule(this, withConfig("Config/Database", DatabaseConfig.CODEC))
    val playerModule = PlayerModule(this)

    // Other modules, usually feature ones.
    val groupsModule = GroupsModule(this, withConfig("Config/Groups", GroupsConfig.CODEC))
    val reinforcementModule = ReinforcementModule(this, withConfig("Config/Reinforcement", ReinforcementConfig.CODEC))
    val surveillanceModule = SurveillanceModule(this, withConfig("Config/Surveillance", SurveillanceConfig.CODEC))
    val aegisModule = AegisModule(this, withConfig("Config/Aegis", AegisConfig.CODEC))
    val worldModule = WorldModule(this, withConfig("Config/World", WorldConfig.CODEC))
    val chatModule = ChatModule(this, withConfig("Config/Chat", ChatConfig.CODEC))
    val welcomeModule = WelcomeModule(this, withConfig("Config/Welcome", WelcomeConfig.CODEC))

    init {
        instance = this
    }

    /**
     * Hytale catches a failed setup and keeps running without the plugin, which would leave every block
     * unprotected. Stop the server instead.
     */
    @Suppress("TooGenericExceptionCaught")
    override fun setup() {
        try {
            setupModules()
        } catch (e: Throwable) {
            LOGGER.atSevere().withCause(e).log("Horizons failed to start, stopping the server")
            HytaleServer.get().shutdownServer(
                ShutdownReason.MOD_ERROR.withMessage(Message.raw("Horizons failed to start: ${e.message}")),
            )
            throw e
        }
    }

    private fun setupModules() {
        LOGGER.atInfo().log("Horizons is starting...")

        // Early setups, these ones should remain first
        databaseModule.setup()
        playerModule.setup()

        // The rest of the setups
        menuModule.setup()
        groupsModule.setup()
        reinforcementModule.setup()
        surveillanceModule.setup()
        aegisModule.setup()
        worldModule.setup()
        chatModule.setup()
        welcomeModule.setup()

        // Last, so metrics can only be read once every module has registered its own
        metricsModule.setup()
    }

    override fun shutdown() {
        metricsModule.shutdown()
        surveillanceModule.shutdown()
        reinforcementModule.shutdown()

        // Shut down the database module last, so data can be saved accurately
        databaseModule.shutdown()
    }

    companion object {
        val LOGGER = HytaleLogger.get("Horizons")

        lateinit var instance: Horizons
            private set
    }
}
