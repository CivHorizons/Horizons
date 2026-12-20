package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.database.WriteDomain
import net.civhorizons.horizons.database.batch
import net.civhorizons.horizons.database.query
import net.civhorizons.horizons.database.uuid
import java.sql.Connection
import java.sql.Timestamp
import javax.sql.DataSource

/**
 * Reads Aegis blocks from Postgres. Writes go through [AegisWriteDomain], on the database writer.
 */
class AegisRepository(private val dataSource: DataSource) {

    /**
     * Every Aegis, in every world.
     */
    fun loadAll(): Map<AegisKey, Aegis> {
        val result = HashMap<AegisKey, Aegis>()
        dataSource.connection.use { connection ->
            connection.query("SELECT id, world_id, x, y, z, kind, group_id, strength, created_at FROM aegis") { row ->
                val kind = AegisKind.entries.firstOrNull { it.name == row.getString("kind") } ?: return@query
                val key = AegisKey(row.uuid("world_id"), row.getInt("x"), row.getInt("y"), row.getInt("z"))
                result[key] = Aegis(
                    id = row.uuid("id"),
                    kind = kind,
                    group = row.uuid("group_id"),
                    strength = row.getFloat("strength"),
                    createdAt = row.getTimestamp("created_at").time,
                )
            }
        }
        return result
    }
}

/**
 * Saves Aegis changes, keyed by position. Register it after [net.civhorizons.horizons.groups.GroupWriteDomain], since
 * an Aegis references its group.
 */
object AegisWriteDomain : WriteDomain<AegisKey, AegisChange> {
    override val name = "aegis"

    override fun flush(connection: Connection, batch: Map<AegisKey, AegisChange>) {
        val upserts = batch.mapNotNull { (key, change) -> (change as? AegisChange.Upsert)?.let { key to it } }

        // An Aegis replaces whatever was at its position before
        connection.batch(
            "DELETE FROM aegis WHERE world_id = ? AND x = ? AND y = ? AND z = ? AND id IS DISTINCT FROM ?::uuid",
            batch.entries,
        ) { (key, change) ->
            arrayOf<Any?>(key.world, key.x, key.y, key.z, (change as? AegisChange.Upsert)?.aegis?.id)
        }

        connection.batch(
            """
            INSERT INTO aegis (id, world_id, x, y, z, kind, group_id, strength, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now())
            ON CONFLICT (id) DO UPDATE SET strength = excluded.strength, updated_at = now()
            """.trimIndent(),
            upserts,
        ) { (key, change) ->
            val aegis = change.aegis
            arrayOf<Any?>(
                aegis.id, key.world, key.x, key.y, key.z, aegis.kind.name, aegis.group, aegis.strength,
                Timestamp(aegis.createdAt),
            )
        }
    }
}
