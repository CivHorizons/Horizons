package net.civhorizons.horizons.player.data

import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.database.writer.WriteDomain
import java.sql.Connection
import java.sql.Timestamp
import java.util.UUID
import javax.sql.DataSource

/**
 * A player who has joined the server.
 *
 * @param createdAt when they first joined
 * @param username their name when last seen, or null if they haven't joined since names were recorded
 * @param lastSeenAt when they were last online, or null if they haven't joined since this was recorded. Up to a
 * minute behind while they are online.
 */
data class HorizonsPlayer(val id: UUID, val createdAt: Long, val username: String?, val lastSeenAt: Long?)

/**
 * Reads players from Postgres. Writes go through [PlayerWriteDomain], on the database writer.
 */
class PlayerRepository(private val dataSource: DataSource) {

    /**
     * Every player who has joined.
     */
    fun loadAll(): Map<UUID, HorizonsPlayer> {
        val result = HashMap<UUID, HorizonsPlayer>()
        dataSource.connection.use { connection ->
            connection.query("SELECT id, created_at, username, last_seen_at FROM player") { row ->
                val id = row.uuid("id")
                result[id] = HorizonsPlayer(
                    id,
                    row.getTimestamp("created_at").time,
                    row.getString("username"),
                    row.getTimestamp("last_seen_at")?.time,
                )
            }
        }
        return result
    }
}

/**
 * Saves players, keyed by id. Register it before any domain that references players.
 */
object PlayerWriteDomain : WriteDomain<UUID, HorizonsPlayer> {
    override val name = "player"

    override fun flush(connection: Connection, batch: Map<UUID, HorizonsPlayer>) {
        connection.batch(
            """
            INSERT INTO player (id, created_at, username, last_seen_at, updated_at) VALUES (?, ?, ?, ?, now())
            ON CONFLICT (id) DO UPDATE SET
                username = excluded.username, last_seen_at = excluded.last_seen_at, updated_at = now()
            """.trimIndent(),
            batch.values,
        ) { player ->
            arrayOf<Any?>(player.id, Timestamp(player.createdAt), player.username, player.lastSeenAt?.let(::Timestamp))
        }
    }
}
