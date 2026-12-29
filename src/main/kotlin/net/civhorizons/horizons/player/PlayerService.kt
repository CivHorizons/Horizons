package net.civhorizons.horizons.player

import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.player.data.HorizonsPlayer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Every player who has joined the server.
 */
class PlayerService(private val writes: DatabaseWriter.Channel<UUID, HorizonsPlayer>) {

    private val players = ConcurrentHashMap<UUID, HorizonsPlayer>()

    fun load(loaded: Map<UUID, HorizonsPlayer>) {
        players.putAll(loaded)
    }

    operator fun get(id: UUID): HorizonsPlayer? = players[id]

    /**
     * Record [id] as a player, if they aren't one already.
     *
     * @return true if they are new
     */
    fun join(id: UUID, now: Long = System.currentTimeMillis()): Boolean {
        val player = HorizonsPlayer(id, now)
        if (players.putIfAbsent(id, player) != null) return false
        writes.enqueue(id, player)
        return true
    }
}
