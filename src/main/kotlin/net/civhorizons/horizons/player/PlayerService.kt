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
     * The players whose last known name contains [text], ignoring case, by name.
     */
    fun search(text: String): List<HorizonsPlayer> =
        players.values.filter { it.username?.contains(text, ignoreCase = true) == true }
            .sortedBy { it.username?.lowercase() }

    /**
     * Record [id] as a player if they aren't one already, with [username] as their name, seen [now].
     *
     * @return true if they are new
     */
    fun join(id: UUID, username: String, now: Long = System.currentTimeMillis()): Boolean {
        var isNew = false
        players.compute(id) { _, known ->
            isNew = known == null
            val player = known?.copy(username = username, lastSeenAt = now)
                ?: HorizonsPlayer(id, now, username, lastSeenAt = now)
            if (player != known) writes.enqueue(id, player)
            player
        }
        return isNew
    }

    /**
     * Record that [id] was online at [now], if they are a player.
     */
    fun seen(id: UUID, now: Long) {
        players.computeIfPresent(id) { _, player ->
            player.copy(lastSeenAt = now).also { if (it != player) writes.enqueue(id, it) }
        }
    }
}
