package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.math.util.ChunkUtil
import net.civhorizons.horizons.database.WriteDomain
import net.civhorizons.horizons.database.batch
import net.civhorizons.horizons.database.bind
import net.civhorizons.horizons.database.query
import net.civhorizons.horizons.database.uuid
import net.civhorizons.horizons.reinforcement.component.BlockPos
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.sql.Connection
import java.sql.Timestamp
import java.util.UUID
import javax.sql.DataSource

/**
 * A chunk section's coordinates: world block coordinates shifted right by [ChunkUtil.BITS].
 */
data class SectionPos(val x: Int, val y: Int, val z: Int) {
    companion object {
        fun of(x: Int, y: Int, z: Int) = SectionPos(x shr ChunkUtil.BITS, y shr ChunkUtil.BITS, z shr ChunkUtil.BITS)
    }
}

/**
 * Where a reinforcement is, across every world.
 */
data class ReinforcementKey(val world: UUID, val x: Int, val y: Int, val z: Int) {
    val section: SectionPos get() = SectionPos.of(x, y, z)
    val pos: BlockPos get() = BlockPos(x, y, z)
}

/**
 * A reinforcement change waiting to be saved.
 */
sealed interface ReinforcementChange {
    /**
     * @param reinforcement a copy nobody changes afterwards
     */
    data class Upsert(val reinforcement: BlockReinforcement) : ReinforcementChange

    data object Delete : ReinforcementChange
}

/**
 * Reads reinforcements from Postgres. Writes go through [ReinforcementWriteDomain] on the database writer.
 */
class ReinforcementRepository(private val dataSource: DataSource) {

    /**
     * The reinforcements in [sections] of [world], by section. Sections with none are left out.
     */
    fun loadSections(
        world: UUID,
        sections: Collection<SectionPos>,
    ): Map<SectionPos, Map<BlockPos, BlockReinforcement>> {
        if (sections.isEmpty()) return emptyMap()
        val result = HashMap<SectionPos, MutableMap<BlockPos, BlockReinforcement>>()
        dataSource.connection.use { connection ->
            val xs = connection.createArrayOf("int4", sections.map { it.x }.toTypedArray())
            val ys = connection.createArrayOf("int4", sections.map { it.y }.toTypedArray())
            val zs = connection.createArrayOf("int4", sections.map { it.z }.toTypedArray())
            connection.query(
                """
                SELECT x, y, z, group_id, material, health, max_health, block_id, created_at FROM reinforcement
                WHERE world_id = ? AND (section_x, section_y, section_z) IN (SELECT * FROM unnest(?, ?, ?))
                """.trimIndent(),
                bind = { it.bind(world, xs, ys, zs) },
            ) { row ->
                val pos = BlockPos(row.getInt("x"), row.getInt("y"), row.getInt("z"))
                result.getOrPut(SectionPos.of(pos.x, pos.y, pos.z)) { HashMap() }[pos] = BlockReinforcement(
                    group = row.uuid("group_id"),
                    material = row.getString("material"),
                    health = row.getFloat("health"),
                    maxHealth = row.getFloat("max_health"),
                    blockId = row.getString("block_id"),
                    createdAt = row.getTimestamp("created_at").time,
                )
            }
        }
        return result
    }
}

/**
 * Saves reinforcement changes. Register it after [net.civhorizons.horizons.groups.GroupWriteDomain], since
 * reinforcements reference groups.
 */
object ReinforcementWriteDomain : WriteDomain<ReinforcementKey, ReinforcementChange> {
    override val name = "reinforcements"

    override fun flush(connection: Connection, batch: Map<ReinforcementKey, ReinforcementChange>) {
        val upserts = batch.mapNotNull { (key, change) -> (change as? ReinforcementChange.Upsert)?.let { key to it } }
        val deletes = batch.filterValues { it == ReinforcementChange.Delete }.keys

        connection.batch(
            """
            INSERT INTO reinforcement
                (world_id, x, y, z, group_id, material, health, max_health, block_id, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())
            ON CONFLICT (world_id, x, y, z) DO UPDATE SET
                group_id = excluded.group_id, material = excluded.material, health = excluded.health,
                max_health = excluded.max_health, block_id = excluded.block_id,
                created_at = excluded.created_at, updated_at = now()
            """.trimIndent(),
            upserts,
        ) { (key, change) ->
            val r = change.reinforcement
            arrayOf<Any?>(
                key.world, key.x, key.y, key.z,
                r.group, r.material, r.health, r.maxHealth, r.blockId, Timestamp(r.createdAt),
            )
        }

        connection.batch("DELETE FROM reinforcement WHERE world_id = ? AND x = ? AND y = ? AND z = ?", deletes) {
            arrayOf<Any?>(it.world, it.x, it.y, it.z)
        }
    }
}
