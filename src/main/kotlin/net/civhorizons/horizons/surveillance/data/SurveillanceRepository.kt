package net.civhorizons.horizons.surveillance.data

import net.civhorizons.horizons.database.sql.batch
import net.civhorizons.horizons.database.sql.bind
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.database.writer.WriteDomain
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogEntry
import net.civhorizons.horizons.surveillance.model.Mute
import net.civhorizons.horizons.surveillance.model.SurveillanceBlock
import net.civhorizons.horizons.surveillance.model.SurveillanceChange
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import java.sql.Connection
import java.sql.ResultSet
import java.sql.Timestamp
import java.util.UUID
import javax.sql.DataSource

/**
 * A surveillance block anywhere, as listed for players who can't see it loaded.
 */
data class ListedBlock(val world: UUID, val pos: BlockPos, val block: SurveillanceBlock)

/**
 * How many log entries a cleanup removed.
 */
data class CleanupResult(val expired: Int, val overflow: Int, val abandoned: Int) {
    val total: Int get() = expired + overflow + abandoned
}

/**
 * Reads surveillance data from Postgres. Writes go through the write domains below, on the database writer.
 */
class SurveillanceRepository(private val dataSource: DataSource) {

    /**
     * The surveillance blocks in [sections] of [world], by section. Sections with none are left out.
     */
    fun loadSections(
        world: UUID,
        sections: Collection<SectionPos>,
    ): Map<SectionPos, Map<BlockPos, SurveillanceBlock>> {
        if (sections.isEmpty()) return emptyMap()
        val result = HashMap<SectionPos, MutableMap<BlockPos, SurveillanceBlock>>()
        dataSource.connection.use { connection ->
            val xs = connection.createArrayOf("int4", sections.map { it.x }.toTypedArray())
            val ys = connection.createArrayOf("int4", sections.map { it.y }.toTypedArray())
            val zs = connection.createArrayOf("int4", sections.map { it.z }.toTypedArray())
            connection.query(
                "SELECT $BLOCK_COLUMNS FROM surveillance_block " +
                    "WHERE world_id = ? AND (section_x, section_y, section_z) IN (SELECT * FROM unnest(?, ?, ?))",
                bind = { it.bind(world, xs, ys, zs) },
            ) { row ->
                val pos = BlockPos(row.getInt("x"), row.getInt("y"), row.getInt("z"))
                result.getOrPut(SectionPos.of(pos.x, pos.y, pos.z)) { HashMap() }[pos] = block(row)
            }
        }
        return result
    }

    /**
     * Every surveillance block of [groups], in any world, loaded or not.
     */
    fun listForGroups(groups: Collection<UUID>): List<ListedBlock> {
        if (groups.isEmpty()) return emptyList()
        val result = ArrayList<ListedBlock>()
        dataSource.connection.use { connection ->
            val ids = connection.createArrayOf("uuid", groups.toTypedArray())
            connection.query(
                "SELECT world_id, $BLOCK_COLUMNS FROM surveillance_block WHERE group_id = ANY(?) ORDER BY name, id",
                bind = { it.bind(ids) },
            ) { row ->
                result += ListedBlock(
                    row.uuid("world_id"),
                    BlockPos(row.getInt("x"), row.getInt("y"), row.getInt("z")),
                    block(row),
                )
            }
        }
        return result
    }

    /**
     * The newest [limit] log entries of [block], newest first.
     */
    fun loadLog(block: UUID, limit: Int): List<LogEntry> {
        val result = ArrayList<LogEntry>()
        dataSource.connection.use { connection ->
            connection.query(
                """
                SELECT id, block_id, at, player_id, username, action, x, y, z, detail FROM surveillance_log
                WHERE block_id = ? ORDER BY at DESC LIMIT ?
                """.trimIndent(),
                bind = { it.bind(block, limit) },
            ) { row ->
                val action = LogAction.entries.firstOrNull { it.name == row.getString("action") } ?: return@query
                result += LogEntry(
                    id = row.uuid("id"),
                    block = row.uuid("block_id"),
                    at = row.getTimestamp("at").time,
                    player = row.getObject("player_id", UUID::class.java),
                    username = row.getString("username"),
                    action = action,
                    x = row.getInt("x"),
                    y = row.getInt("y"),
                    z = row.getInt("z"),
                    detail = row.getString("detail"),
                )
            }
        }
        return result
    }

    fun loadMutes(): Set<Mute> {
        val result = HashSet<Mute>()
        dataSource.connection.use { connection ->
            connection.query("SELECT player_id, group_id FROM surveillance_mute") { row ->
                result += Mute(row.uuid("player_id"), row.uuid("group_id"))
            }
        }
        return result
    }

    /**
     * Remove log entries older than [expireBefore], all but the newest [maxEntries] of each block, and every entry of
     * blocks no member has visited since [abandonedBefore]. Times are epoch milliseconds.
     */
    fun cleanup(expireBefore: Long, maxEntries: Int, abandonedBefore: Long): CleanupResult =
        dataSource.connection.use { connection ->
            val expired = connection.prepareStatement("DELETE FROM surveillance_log WHERE at < ?").use {
                it.bind(Timestamp(expireBefore))
                it.executeUpdate()
            }
            val overflow = connection.prepareStatement(
                """
                DELETE FROM surveillance_log WHERE id IN (
                    SELECT id FROM (
                        SELECT id, row_number() OVER (PARTITION BY block_id ORDER BY at DESC) AS newness
                        FROM surveillance_log
                    ) ranked WHERE newness > ?
                )
                """.trimIndent(),
            ).use {
                it.bind(maxEntries)
                it.executeUpdate()
            }
            val abandoned = connection.prepareStatement(
                """
                DELETE FROM surveillance_log log USING surveillance_block block
                WHERE log.block_id = block.id AND block.last_member_visit < ?
                """.trimIndent(),
            ).use {
                it.bind(Timestamp(abandonedBefore))
                it.executeUpdate()
            }
            CleanupResult(expired, overflow, abandoned)
        }

    private companion object {
        const val BLOCK_COLUMNS = "id, x, y, z, kind, group_id, name, last_member_visit, created_at"

        fun block(row: ResultSet) = SurveillanceBlock(
            id = row.uuid("id"),
            kind = SurveillanceKind.valueOf(row.getString("kind")),
            group = row.uuid("group_id"),
            name = row.getString("name"),
            lastMemberVisit = row.getTimestamp("last_member_visit").time,
            createdAt = row.getTimestamp("created_at").time,
        )
    }
}

/**
 * Saves surveillance block changes, keyed by position. Register it after
 * [net.civhorizons.horizons.groups.data.GroupWriteDomain], since blocks reference groups.
 */
object SurveillanceBlockWriteDomain : WriteDomain<BlockKey, SurveillanceChange> {
    override val name = "surveillance blocks"

    override fun flush(connection: Connection, batch: Map<BlockKey, SurveillanceChange>) {
        val upserts = batch.mapNotNull { (key, change) -> (change as? SurveillanceChange.Upsert)?.let { key to it } }

        // A block replaces whatever was at its position before, which takes that one's log with it
        connection.batch(
            "DELETE FROM surveillance_block " +
                "WHERE world_id = ? AND x = ? AND y = ? AND z = ? AND id IS DISTINCT FROM ?::uuid",
            batch.entries,
        ) { (key, change) ->
            arrayOf<Any?>(key.world, key.x, key.y, key.z, (change as? SurveillanceChange.Upsert)?.block?.id)
        }

        connection.batch(
            """
            INSERT INTO surveillance_block
                (id, world_id, x, y, z, kind, group_id, name, last_member_visit, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())
            ON CONFLICT (id) DO UPDATE SET
                name = excluded.name, last_member_visit = excluded.last_member_visit, updated_at = now()
            """.trimIndent(),
            upserts,
        ) { (key, change) ->
            val block = change.block
            arrayOf<Any?>(
                block.id, key.world, key.x, key.y, key.z, block.kind.name, block.group, block.name,
                Timestamp(block.lastMemberVisit), Timestamp(block.createdAt),
            )
        }
    }
}

/**
 * Saves Sentinel log entries, keyed by entry id. Register it after [SurveillanceBlockWriteDomain].
 *
 * Entries of a block removed in the meantime are skipped.
 */
object SurveillanceLogWriteDomain : WriteDomain<UUID, LogEntry> {
    override val name = "surveillance log"

    override fun flush(connection: Connection, batch: Map<UUID, LogEntry>) {
        connection.batch(
            """
            INSERT INTO surveillance_log (id, block_id, at, player_id, username, action, x, y, z, detail)
            SELECT ?::uuid, ?::uuid, ?::timestamptz, ?::uuid, ?::text, ?::text, ?::int, ?::int, ?::int, ?::text
            WHERE EXISTS (SELECT 1 FROM surveillance_block WHERE id = ?::uuid)
            ON CONFLICT (id) DO NOTHING
            """.trimIndent(),
            batch.values,
        ) { entry ->
            arrayOf<Any?>(
                entry.id, entry.block, Timestamp(entry.at), entry.player, entry.username, entry.action.name,
                entry.x, entry.y, entry.z, entry.detail, entry.block,
            )
        }
    }
}

/**
 * Saves mutes: true adds one, false removes it. Register it after
 * [net.civhorizons.horizons.groups.data.GroupWriteDomain], since mutes reference groups.
 */
object SurveillanceMuteWriteDomain : WriteDomain<Mute, Boolean> {
    override val name = "surveillance mutes"

    override fun flush(connection: Connection, batch: Map<Mute, Boolean>) {
        connection.batch(
            "INSERT INTO surveillance_mute (player_id, group_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
            batch.filterValues { it }.keys,
        ) { arrayOf<Any?>(it.player, it.group) }
        connection.batch(
            "DELETE FROM surveillance_mute WHERE player_id = ? AND group_id = ?",
            batch.filterValues { !it }.keys,
        ) { arrayOf<Any?>(it.player, it.group) }
    }
}
