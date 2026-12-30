package net.civhorizons.horizons.player.data

import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.player.PlayerService
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The sessions of everyone online.
 *
 * Each belongs to a connection, not a player. Hytale can report the same connection closing several times, even after
 * the player is back on a new one, and reports it for duplicate logins it turned away.
 */
class PlayerSessions(
    private val players: PlayerService,
    private val writes: DatabaseWriter.Channel<UUID, PlayerSession>,
) {
    private val open = ConcurrentHashMap<Any, PlayerSession>()

    /**
     * Start a session for [player] on [connection], unless it already has one.
     */
    fun start(connection: Any, player: UUID, now: Long = System.currentTimeMillis()) {
        // Saved while the map holds the key, so a start and an end can't be saved in the wrong order
        open.computeIfAbsent(connection) {
            PlayerSession(UUID.randomUUID(), player, now).also { writes.enqueue(it.id, it) }
        }
    }

    /**
     * End the session on [connection], if it has one.
     */
    fun end(connection: Any, now: Long = System.currentTimeMillis()) {
        open.computeIfPresent(connection) { _, session ->
            // The clock can be set back during a session
            val endedAt = now.coerceAtLeast(session.startedAt)
            writes.enqueue(session.id, session.copy(endedAt = endedAt))
            players.seen(session.player, endedAt)
            null
        }
    }

    fun endAll(now: Long = System.currentTimeMillis()) = open.keys.forEach { end(it, now) }

    /**
     * Record everyone online as seen, so sessions cut off by a crash can be ended close to when it happened.
     */
    fun markSeen(now: Long = System.currentTimeMillis()) = open.values.forEach { players.seen(it.player, now) }
}
