package net.civhorizons.horizons.discord.data

import net.civhorizons.horizons.database.sql.bind
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.discord.model.LinkedAccount
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

/**
 * Reads which players have linked their Discord accounts, from the Discord bot's own tables.
 */
class LinkedAccountRepository(private val dataSource: DataSource) {

    /**
     * Whether the bot has been set up on this database, and the game may read its links.
     */
    fun isAvailable(): Boolean {
        var isAvailable = false
        dataSource.connection.use { connection ->
            connection.query(
                """
                SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'discord' AND c.relname = 'linked_account'
                    AND has_schema_privilege(n.oid, 'USAGE') AND has_table_privilege(c.oid, 'SELECT')
                """.trimIndent(),
            ) { isAvailable = true }
        }
        return isAvailable
    }

    /**
     * Whether [player] has a Discord account linked now.
     */
    fun isLinked(player: UUID): Boolean {
        var isLinked = false
        dataSource.connection.use { connection ->
            connection.query(
                "SELECT 1 FROM discord.linked_account WHERE unlinked_at IS NULL AND player_id = ?",
                { it.bind(player) },
            ) { isLinked = true }
        }
        return isLinked
    }

    /**
     * The accounts linked after [time] that still are.
     */
    fun linkedAfter(time: OffsetDateTime): List<LinkedAccount> = buildList {
        dataSource.connection.use { connection ->
            connection.query(
                """
                SELECT code_id, player_id, linked_at FROM discord.linked_account
                WHERE unlinked_at IS NULL AND linked_at > ? ORDER BY linked_at
                """.trimIndent(),
                { it.bind(time) },
            ) {
                val linkedAt = it.getObject("linked_at", OffsetDateTime::class.java)
                add(LinkedAccount(it.uuid("code_id"), it.uuid("player_id"), linkedAt))
            }
        }
    }
}
