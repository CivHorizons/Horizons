package net.civhorizons.horizons.database

import com.zaxxer.hikari.HikariDataSource
import net.civhorizons.horizons.database.sql.Postgres
import net.civhorizons.horizons.metrics.testMetrics
import org.testcontainers.postgresql.PostgreSQLContainer

/**
 * One throwaway Postgres for the whole test run, migrated with the real migrations. Needs Docker.
 */
object TestDatabase {
    private val container: PostgreSQLContainer by lazy {
        PostgreSQLContainer("postgres:17").also { it.start() }
    }

    val dataSource: HikariDataSource by lazy {
        Postgres.createPool(
            DatabaseConfig(jdbcUrl = container.jdbcUrl, username = container.username, password = container.password),
            testMetrics(),
        ).also(Postgres::migrate)
    }

    fun logSevere(message: String, cause: Throwable?) {
        System.err.println(message)
        cause?.printStackTrace()
    }

    /**
     * Empty every table, for a fresh start in each test.
     */
    fun reset() {
        dataSource.connection.use { connection ->
            connection.createStatement().use {
                it.execute(
                    "TRUNCATE player, player_task, player_pinned_task_list, player_session, player_ban, " +
                        "player_warning, offense, discord_link_code, aegis, surveillance_log, " +
                        "surveillance_block, reinforcement, group_player_settings, group_event, group_invite, " +
                        "group_member, group_role, horizons_group",
                )
            }
        }
    }
}
