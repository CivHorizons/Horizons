package net.civhorizons.horizons.aegis.data

import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.aegis.model.AegisChange
import net.civhorizons.horizons.aegis.model.AegisKind
import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.database.writer.WriteDomain
import net.civhorizons.horizons.util.BlockKey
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
    fun loadAll(): Map<BlockKey, Aegis> {
        val result = HashMap<BlockKey, Aegis>()
        dataSource.connection.use { connection ->
            connection.query("SELECT id, world_id, x, y, z, kind, group_id, damage, created_at FROM aegis") { row ->
                val kind = AegisKind.entries.firstOrNull { it.name == row.getString("kind") } ?: return@query
                val key = BlockKey(row.uuid("world_id"), row.getInt("x"), row.getInt("y"), row.getInt("z"))
                result[key] = Aegis(
                    id = row.uuid("id"),
                    kind = kind,
                    group = row.uuid("group_id"),
                    damage = row.getFloat("damage"),
                    createdAt = row.getTimestamp("created_at").time,
                )
            }
        }
        return result
    }
}

/**
 * Saves Aegis changes, keyed by position. Register it after [net.civhorizons.horizons.groups.data.GroupWriteDomain],
 * since an Aegis references its group.
 */
object AegisWriteDomain : WriteDomain<BlockKey, AegisChange> {
    override val name = "aegis"

    override fun flush(connection: Connection, batch: Map<BlockKey, AegisChange>) {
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
            INSERT INTO aegis (id, world_id, x, y, z, kind, group_id, damage, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, now())
            ON CONFLICT (id) DO UPDATE SET damage = excluded.damage, updated_at = now()
            """.trimIndent(),
            upserts,
        ) { (key, change) ->
            val aegis = change.aegis
            arrayOf<Any?>(
                aegis.id, key.world, key.x, key.y, key.z, aegis.kind.name, aegis.group, aegis.damage,
                Timestamp(aegis.createdAt),
            )
        }
    }
}
