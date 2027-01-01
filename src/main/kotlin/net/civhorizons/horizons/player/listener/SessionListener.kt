package net.civhorizons.horizons.player.listener

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.player.data.PlayerSessions
import net.civhorizons.horizons.util.onWorldThread

/**
 * Starts a session when a player gets into the world, and ends it when they leave the server.
 */
class SessionListener(private val sessions: PlayerSessions) {

    // Also fires when a player changes worlds, which doesn't start another session
    fun onPlayerReady(event: PlayerReadyEvent) = event.onWorldThread { playerRef ->
        sessions.start(playerRef, playerRef.uuid)
        // They may have left just before the session started, with nothing to end yet
        if (!playerRef.packetHandler.stillActive()) sessions.end(playerRef)
    }

    fun onPlayerDisconnect(event: PlayerDisconnectEvent) = sessions.end(event.playerRef)
}
