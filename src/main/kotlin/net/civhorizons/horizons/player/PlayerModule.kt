package net.civhorizons.horizons.player

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.player.data.PlayerRepository
import net.civhorizons.horizons.player.data.PlayerSessionRepository
import net.civhorizons.horizons.player.data.PlayerSessionWriteDomain
import net.civhorizons.horizons.player.data.PlayerSessions
import net.civhorizons.horizons.player.data.PlayerWriteDomain
import net.civhorizons.horizons.player.listener.FirstJoinListener
import net.civhorizons.horizons.player.listener.SessionListener
import net.civhorizons.horizons.player.task.LastSeenTask

/**
 * The players who have joined the server, when they were on it, and the welcome book they are given on their first
 * join.
 */
class PlayerModule(horizons: Horizons) : HorizonsModule(horizons) {

    val config: PlayerConfig by configFile("Config/Player", PlayerConfig.CODEC)

    lateinit var service: PlayerService
        private set

    private lateinit var sessions: PlayerSessions

    override fun setup() {
        val database = horizons.databaseModule
        service = PlayerService(database.writer.register(PlayerWriteDomain))

        val loaded = PlayerRepository(database.dataSource).loadAll()
        service.load(loaded)
        LOGGER.atInfo().log("Loaded %d players", loaded.size)

        val firstJoinListener = FirstJoinListener(service, config.welcome)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { firstJoinListener.onPlayerReady(it) }

        val unfinished = PlayerSessionRepository(database.dataSource).endUnfinished()
        if (unfinished > 0) LOGGER.atInfo().log("Ended %d sessions the last run left open", unfinished)

        sessions = PlayerSessions(service, database.writer.register(PlayerSessionWriteDomain))
        // After the first join listener, so that new players are recorded before their session
        val sessionListener = SessionListener(sessions)
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { sessionListener.onPlayerReady(it) }
        horizons.eventRegistry.registerGlobal(PlayerDisconnectEvent::class.java) {
            sessionListener.onPlayerDisconnect(it)
        }
        LastSeenTask(sessions).start(horizons.taskRegistry)
    }

    // Hytale disconnects everyone first, but a login already under way can slip past that
    override fun shutdown() {
        if (::sessions.isInitialized) sessions.endAll()
    }

    companion object {
        val LOGGER = Horizons.LOGGER.getSubLogger("PlayerModule")
    }
}
