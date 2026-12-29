package net.civhorizons.horizons.player

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.player.data.PlayerRepository
import net.civhorizons.horizons.player.data.PlayerWriteDomain
import net.civhorizons.horizons.player.event.FirstJoinListener

/**
 * The players who have joined the server, and the welcome book they are given on their first join.
 */
class PlayerModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: PlayerConfig by configFile("Config/Player", PlayerConfig.CODEC)

    lateinit var service: PlayerService
        private set

    override fun setup() {
        val database = horizons.databaseModule
        service = PlayerService(database.writer.register(PlayerWriteDomain))

        val loaded = PlayerRepository(database.dataSource).loadAll()
        service.load(loaded)
        LOGGER.atInfo().log("Loaded %d players", loaded.size)

        val firstJoinListener = FirstJoinListener(service, config.welcome)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { firstJoinListener.onPlayerReady(it) }
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("PlayerModule")
    }
}
