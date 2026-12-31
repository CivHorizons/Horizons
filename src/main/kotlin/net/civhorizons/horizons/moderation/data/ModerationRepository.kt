package net.civhorizons.horizons.moderation.data

import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.database.sql.uuidOrNull
import net.civhorizons.horizons.database.writer.WriteDomain
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanLift
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Warning
import java.sql.Connection
import java.sql.ResultSet
import java.sql.Timestamp
import java.util.UUID
import javax.sql.DataSource

/**
 * Reads bans and warnings from Postgres, and saves the standard offenses. Bans and warnings are written through
 * [BanWriteDomain] and [WarningWriteDomain], on the database writer.
 */
class ModerationRepository(private val dataSource: DataSource) {

    /**
     * Every ban ever given, oldest first. Throws if any of them can't be read, so none is skipped.
     */
    fun loadBans(): List<Ban> {
        val result = mutableListOf<Ban>()
        dataSource.connection.use { connection ->
            connection.query(
                """
                SELECT id, player_id, username, scope, offense, reason, notes, issued_by, created_at, expires_at,
                       lifted_at, lifted_by, lift_reason
                FROM player_ban ORDER BY created_at, id
                """.trimIndent(),
            ) { row ->
                result += Ban(
                    id = row.uuid("id"),
                    player = row.uuid("player_id"),
                    username = row.getString("username"),
                    scope = BanScope.valueOf(row.getString("scope")),
                    offense = row.getString("offense"),
                    reason = row.getString("reason"),
                    notes = row.getString("notes"),
                    issuer = row.uuidOrNull("issued_by"),
                    createdAt = row.getTimestamp("created_at").time,
                    expiresAt = row.getTimestamp("expires_at")?.time,
                    lift = row.lift(),
                )
            }
        }
        return result
    }

    private fun ResultSet.lift(): BanLift? =
        getTimestamp("lifted_at")?.let { BanLift(uuidOrNull("lifted_by"), it.time, getString("lift_reason")) }

    /**
     * Every warning ever given, oldest first.
     */
    fun loadWarnings(): List<Warning> {
        val result = mutableListOf<Warning>()
        dataSource.connection.use { connection ->
            connection.query(
                """
                SELECT id, player_id, username, offense, reason, notes, issued_by, created_at, confirmed_at
                FROM player_warning ORDER BY created_at, id
                """.trimIndent(),
            ) { row ->
                result += Warning(
                    id = row.uuid("id"),
                    player = row.uuid("player_id"),
                    username = row.getString("username"),
                    offense = row.getString("offense"),
                    reason = row.getString("reason"),
                    notes = row.getString("notes"),
                    issuer = row.uuidOrNull("issued_by"),
                    createdAt = row.getTimestamp("created_at").time,
                    confirmedAt = row.getTimestamp("confirmed_at")?.time,
                )
            }
        }
        return result
    }

    /**
     * Save the names of [offenses], for whoever reads the database without the config. Ones saved before are kept, as
     * bans and warnings may still be for them.
     */
    fun saveOffenses(offenses: Collection<Offense>) {
        dataSource.connection.use { connection ->
            connection.batch(
                "INSERT INTO offense (id, name) VALUES (?, ?) ON CONFLICT (id) DO UPDATE SET name = excluded.name",
                offenses,
            ) { arrayOf(it.id, it.name) }
        }
    }
}

/**
 * Saves bans, keyed by id. Only a ban's lift changes after it's given.
 */
object BanWriteDomain : WriteDomain<UUID, Ban> {
    override val name = "ban"

    override fun flush(connection: Connection, batch: Map<UUID, Ban>) {
        connection.batch(
            """
            INSERT INTO player_ban (id, player_id, username, scope, offense, reason, notes, issued_by, created_at,
                                    expires_at, lifted_at, lifted_by, lift_reason)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET lifted_at = excluded.lifted_at, lifted_by = excluded.lifted_by,
                                           lift_reason = excluded.lift_reason
            """.trimIndent(),
            batch.values,
        ) { ban ->
            arrayOf<Any?>(
                ban.id, ban.player, ban.username, ban.scope.name, ban.offense, ban.reason, ban.notes,
                ban.issuer, Timestamp(ban.createdAt), ban.expiresAt?.let(::Timestamp),
                ban.lift?.at?.let(::Timestamp), ban.lift?.by, ban.lift?.reason,
            )
        }
    }
}

/**
 * Saves warnings, keyed by id. Only whether the player confirmed one changes after it's given.
 */
object WarningWriteDomain : WriteDomain<UUID, Warning> {
    override val name = "warning"

    override fun flush(connection: Connection, batch: Map<UUID, Warning>) {
        connection.batch(
            """
            INSERT INTO player_warning (id, player_id, username, offense, reason, notes, issued_by, created_at,
                                        confirmed_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO UPDATE SET confirmed_at = excluded.confirmed_at
            """.trimIndent(),
            batch.values,
        ) { warning ->
            arrayOf<Any?>(
                warning.id, warning.player, warning.username, warning.offense, warning.reason, warning.notes,
                warning.issuer, Timestamp(warning.createdAt), warning.confirmedAt?.let(::Timestamp),
            )
        }
    }
}
