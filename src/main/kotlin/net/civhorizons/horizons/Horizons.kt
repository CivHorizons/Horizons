package net.civhorizons.horizons

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.ShutdownReason
import com.hypixel.hytale.server.core.plugin.JavaPlugin
import com.hypixel.hytale.server.core.plugin.JavaPluginInit
import com.hypixel.hytale.server.core.util.Config
import net.civhorizons.horizons.aegis.AegisModule
import net.civhorizons.horizons.chat.ChatModule
import net.civhorizons.horizons.database.DatabaseModule
import net.civhorizons.horizons.discord.DiscordModule
import net.civhorizons.horizons.groups.GroupsModule
import net.civhorizons.horizons.hud.HudModule
import net.civhorizons.horizons.menu.MenuModule
import net.civhorizons.horizons.metrics.MetricsModule
import net.civhorizons.horizons.moderation.ModerationModule
import net.civhorizons.horizons.player.PlayerModule
import net.civhorizons.horizons.reinforcement.ReinforcementModule
import net.civhorizons.horizons.surveillance.SurveillanceModule
import net.civhorizons.horizons.tasks.TasksModule
import net.civhorizons.horizons.world.WorldModule

class Horizons(init: JavaPluginInit) : JavaPlugin(init) {

    private val modules = mutableListOf<HorizonsModule>()

    // Modules start in the order added and shut down in reverse.
    //
    // If you need to reference other modules:
    // - In the constructor, you can only reference earlier modules
    // - In the setup function, anything from earlier modules, or constructor setup variables from later ones
    // - After setup, anything.
    //
    // Try to keep references between modules to things that make sense. They should be more or less... modular.

    // First to start and last to stop, so every change made until then is saved
    val databaseModule = add(DatabaseModule(this))

    val moderationModule = add(ModerationModule(this))
    val playerModule = add(PlayerModule(this))
    val menuModule = add(MenuModule(this))
    val groupsModule = add(GroupsModule(this))
    val reinforcementModule = add(ReinforcementModule(this))
    val surveillanceModule = add(SurveillanceModule(this))
    val aegisModule = add(AegisModule(this))
    val worldModule = add(WorldModule(this))
    val chatModule = add(ChatModule(this))
    val discordModule = add(DiscordModule(this))
    val tasksModule = add(TasksModule(this))
    val hudModule = add(HudModule(this))

    // Last, so metrics can only be read once every module has registered theirs
    val metricsModule = add(MetricsModule(this))

    init {
        instance = this
    }

    /**
     * Stop the plugin if a setup fails. Otherwise, hytale would keep running without the plugin.
     */
    @Suppress("TooGenericExceptionCaught")
    override fun setup() {
        try {
            LOGGER.atInfo().log("Horizons is starting...")
            modules.forEach { it.start() }
        } catch (e: Throwable) {
            LOGGER.atSevere().withCause(e).log("Horizons failed to start, stopping the server")

            HytaleServer.get().shutdownServer(ShutdownReason.MOD_ERROR.withMessage(
                Message.raw("Horizons failed to start: ${e.message}")
            ))
            throw e
        }
    }

    override fun shutdown() {
        // Keep trucking if a shutdown fails. Otherwise, we might not make it to the database save.
        modules.asReversed().forEach { module ->
            runCatching { module.shutdown() }.onFailure {
                LOGGER.atSevere().withCause(it).log("%s failed to shut down", module.javaClass.simpleName)
            }
        }
    }

    private fun <T : HorizonsModule> add(module: T): T = module.also { modules += it }

    /**
     * Open a config file in the plugin's folder. Hytale only allows this during construction.
     */
    internal fun <T> openConfig(path: String, codec: BuilderCodec<T>): Config<T> = withConfig(path, codec)

    companion object {
        val LOGGER = HytaleLogger.get("Horizons")

        lateinit var instance: Horizons
            private set
    }
}
