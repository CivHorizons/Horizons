package net.civhorizons.horizons.discord.data

import net.civhorizons.horizons.database.sql.bind
import net.civhorizons.horizons.discord.model.LinkCode
import java.sql.SQLException
import javax.sql.DataSource
import kotlin.time.Duration

/**
 * Saves link codes to Postgres.
 */
class LinkCodeRepository(private val dataSource: DataSource) {

    /**
     * Save [code] in place of its player's last one, and delete codes that have expired. It expires after [lifetime]
     * by the database's clock, which the bot goes by too.
     *
     * @return false if another player has the same code
     */
    fun save(code: LinkCode, lifetime: Duration): Boolean = dataSource.connection.use { connection ->
        connection.prepareStatement("DELETE FROM discord_link_code WHERE expires_at <= now()").use {
            it.executeUpdate()
        }
        try {
            connection.prepareStatement(
                """
                INSERT INTO discord_link_code (id, player_id, code, expires_at)
                VALUES (?, ?, ?, now() + ? * interval '1 second')
                ON CONFLICT (player_id) DO UPDATE SET id = excluded.id, code = excluded.code,
                    created_at = excluded.created_at, expires_at = excluded.expires_at
                """.trimIndent(),
            ).use {
                it.bind(code.id, code.player, code.code, lifetime.inWholeSeconds)
                it.executeUpdate()
            }
            true
        } catch (e: SQLException) {
            if (e.sqlState != UNIQUE_VIOLATION) throw e
            false
        }
    }

    private companion object {
        const val UNIQUE_VIOLATION = "23505"
    }
}
