package net.civhorizons.horizons.discord

import com.hypixel.hytale.server.core.HytaleServer
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.discord.command.LinkCommand
import net.civhorizons.horizons.discord.data.LinkCodeRepository
import net.civhorizons.horizons.discord.data.LinkedAccountRepository
import net.civhorizons.horizons.discord.task.DiscordLinkCheck

/**
 * The game's side of the Discord bot, which is a program of its own.
 */
class DiscordModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: DiscordConfig by configFile("Config/Discord", DiscordConfig.CODEC)

    lateinit var service: DiscordService
        private set

    /**
     * Whether the bot is set up, so players can link their accounts.
     */
    var canLink = false
        private set

    override fun setup() {
        val database = horizons.databaseModule
        val links = LinkedAccountRepository(database.dataSource)
        service = DiscordService(
            LinkCodeRepository(database.dataSource),
            links,
            database.loaderExecutor,
            config.linkCodeLifetime,
        )
        horizons.commandRegistry.registerCommand(LinkCommand(service))

        canLink = links.isAvailable()
        if (canLink) {
            DiscordLinkCheck(links, database.loaderExecutor, HytaleServer.get().eventBus).start(horizons.taskRegistry)
        } else {
            LOGGER.atWarning().log("The Discord bot isn't set up, so nobody can link their account")
        }
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("DiscordModule")
    }
}
