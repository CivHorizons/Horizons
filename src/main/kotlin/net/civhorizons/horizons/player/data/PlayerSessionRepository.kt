package net.civhorizons.horizons.player.data

import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.writer.WriteDomain
import java.sql.Connection
import java.sql.Timestamp
import java.util.UUID
import javax.sql.DataSource

/**
 * A stretch of time a player spent on the server.
 *
 * @param endedAt when they left, or null while they are online
 */
data class PlayerSession(val id: UUID, val player: UUID, val startedAt: Long, val endedAt: Long? = null)

/**
 * Repairs sessions in Postgres. Writes go through [PlayerSessionWriteDomain], on the database writer.
 */
class PlayerSessionRepository(private val dataSource: DataSource) {

    /**
     * End the sessions a crash left open, at the time their player was last seen. Call before anyone can join.
     *
     * @return how many there were
     */
    fun endUnfinished(): Int = dataSource.connection.use { connection ->
        // GREATEST ignores nulls, so a player with no last seen time gets an empty session
        val sql = """
            UPDATE player_session SET ended_at = GREATEST(
                started_at, (SELECT last_seen_at FROM player WHERE player.id = player_session.player_id)
            )
            WHERE ended_at IS NULL
        """.trimIndent()
        connection.prepareStatement(sql).use { it.executeUpdate() }
    }
}

/**
 * Saves sessions, keyed by id.
 */
object PlayerSessionWriteDomain : WriteDomain<UUID, PlayerSession> {
    override val name = "player sessions"

    override fun flush(connection: Connection, batch: Map<UUID, PlayerSession>) {
        connection.batch(
            """
            INSERT INTO player_session (id, player_id, started_at, ended_at) VALUES (?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET ended_at = excluded.ended_at
            """.trimIndent(),
            batch.values,
        ) { session ->
            arrayOf<Any?>(
                session.id, session.player, Timestamp(session.startedAt), session.endedAt?.let(::Timestamp),
            )
        }
    }
}
