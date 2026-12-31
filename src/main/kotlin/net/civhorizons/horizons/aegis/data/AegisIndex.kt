package net.civhorizons.horizons.aegis.data

import com.hypixel.hytale.math.util.ChunkUtil
import net.civhorizons.horizons.aegis.model.Aegis
import net.civhorizons.horizons.util.BlockKey
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Every active Aegis, by the chunk columns its field reaches, so the fields over a block are found without the
 * database. Holds every Aegis, loaded or not, because a field reaches well past its own chunk.
 *
 * Each world's fields are only changed on that world's thread, once loading is done. They may be read from any thread.
 */
class AegisIndex {

    /**
     * An Aegis, with where it is and how far its field reached when indexed.
     */
    class Entry(val key: BlockKey, val aegis: Aegis, val radius: Int)

    private data class Column(val x: Int, val z: Int)

    private class WorldFields {
        val byKey = ConcurrentHashMap<BlockKey, Entry>()
        val byColumn = ConcurrentHashMap<Column, List<Entry>>()
    }

    private val worlds = ConcurrentHashMap<UUID, WorldFields>()

    val size: Int get() = worlds.values.sumOf { it.byKey.size }

    operator fun get(key: BlockKey): Entry? = worlds[key.world]?.byKey?.get(key)

    /**
     * Add [aegis] at [key], replacing whatever was there.
     */
    fun put(key: BlockKey, aegis: Aegis, radius: Int) {
        remove(key)
        val fields = worlds.computeIfAbsent(key.world) { WorldFields() }
        val entry = Entry(key, aegis, radius.coerceAtLeast(0))
        fields.byKey[key] = entry
        columns(entry).forEach { fields.byColumn.merge(it, listOf(entry), List<Entry>::plus) }
    }

    @Suppress("ReturnCount")
    fun remove(key: BlockKey): Entry? {
        val fields = worlds[key.world] ?: return null
        val entry = fields.byKey.remove(key) ?: return null
        columns(entry).forEach { column ->
            fields.byColumn.computeIfPresent(column) { _, entries -> (entries - entry).ifEmpty { null } }
        }
        return entry
    }

    /**
     * Remove every Aegis in [world], once its thread has stopped for good.
     */
    fun removeWorld(world: UUID) {
        worlds.remove(world)
    }

    /**
     * Every Aegis of [groups], in every world. Read from another world's thread, an Aegis may be a moment out of date.
     */
    fun ofGroups(groups: Set<UUID>): List<Entry> =
        worlds.values.flatMap { fields -> fields.byKey.values.filter { it.aegis.group in groups } }

    /**
     * Every Aegis in [world].
     */
    fun inWorld(world: UUID): Collection<Entry> = worlds[world]?.byKey?.values.orEmpty()

    /**
     * The Aegis whose fields may reach the column at [x], [z] of [world]. Check each field's shape for the exact
     * answer. The list never changes, even if the index does while it is read.
     */
    fun near(world: UUID, x: Int, z: Int): List<Entry> =
        worlds[world]?.byColumn?.get(Column(x shr ChunkUtil.BITS, z shr ChunkUtil.BITS))?: emptyList()

    private fun columns(entry: Entry): List<Column> {
        val key = entry.key
        val r = entry.radius
        val columns = ArrayList<Column>()
        for (cx in ((key.x - r) shr ChunkUtil.BITS)..((key.x + r) shr ChunkUtil.BITS)) {
            for (cz in ((key.z - r) shr ChunkUtil.BITS)..((key.z + r) shr ChunkUtil.BITS)) {
                columns += Column(cx, cz)
            }
        }
        return columns
    }
}
