package net.civhorizons.horizons.discord

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.discord.command.LinkCommand
import net.civhorizons.horizons.discord.data.LinkCodeRepository

/**
 * The game's side of the Discord bot, which is a program of its own.
 */
class DiscordModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: DiscordConfig by configFile("Config/Discord", DiscordConfig.CODEC)

    lateinit var service: DiscordService
        private set

    override fun setup() {
        val database = horizons.databaseModule
        service = DiscordService(
            LinkCodeRepository(database.dataSource),
            database.loaderExecutor,
            config.linkCodeLifetime,
        )
        horizons.commandRegistry.registerCommand(LinkCommand(service))
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("DiscordModule")
    }
}
