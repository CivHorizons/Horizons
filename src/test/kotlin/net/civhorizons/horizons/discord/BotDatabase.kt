package net.civhorizons.horizons.discord

import net.civhorizons.horizons.database.TestDatabase
import java.util.UUID

/**
 * The Discord bot's tables, in the test database.
 */
class BotDatabase {

    // Only a schema made here is ever dropped, in case the tests are pointed at a database a bot uses
    private var made = false

    fun createSchema() {
        execute("CREATE SCHEMA discord")
        made = true
    }

    /**
     * As the bot's own migration makes it.
     */
    fun createTable() = execute(
        """
        CREATE TABLE discord.linked_account (
            code_id     uuid PRIMARY KEY,
            discord_id  bigint      NOT NULL,
            player_id   uuid        NOT NULL,
            linked_at   timestamptz NOT NULL DEFAULT now(),
            unlinked_at timestamptz,
            CHECK (unlinked_at >= linked_at)
        );
        CREATE UNIQUE INDEX linked_account_discord ON discord.linked_account (discord_id) WHERE unlinked_at IS NULL;
        CREATE UNIQUE INDEX linked_account_player ON discord.linked_account (player_id) WHERE unlinked_at IS NULL;
        """.trimIndent(),
    )

    /**
     * Link [player]. Both times are SQL.
     */
    fun link(player: UUID, linkedAt: String = "now()", unlinkedAt: String = "NULL") = execute(
        """
        INSERT INTO discord.linked_account
        VALUES (gen_random_uuid(), ${player.leastSignificantBits}, '$player', $linkedAt, $unlinkedAt)
        """.trimIndent(),
    )

    fun unlink(player: UUID) = execute(
        "UPDATE discord.linked_account SET unlinked_at = now() WHERE player_id = '$player' AND unlinked_at IS NULL",
    )

    fun remove() {
        if (made) execute("DROP SCHEMA discord CASCADE")
        made = false
    }

    private fun execute(sql: String) = TestDatabase.dataSource.connection.use { connection ->
        connection.createStatement().use { it.execute(sql) }
        Unit
    }
}
