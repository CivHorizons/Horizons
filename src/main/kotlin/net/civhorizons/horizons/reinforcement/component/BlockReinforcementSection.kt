package net.civhorizons.horizons.reinforcement.component

import com.hypixel.hytale.component.Component
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import it.unimi.dsi.fastutil.shorts.Short2ObjectMap
import it.unimi.dsi.fastutil.shorts.Short2ObjectOpenHashMap
import java.util.UUID

/**
 * The reinforced blocks of one loaded chunk section, keyed by section block index.
 *
 * Postgres holds the reinforcements; this is the live copy for a loaded section. It's never saved with the chunk.
 * Each section starts [State.LOADING] and becomes [State.READY] once
 * [net.civhorizons.horizons.reinforcement.ReinforcementLoader] has filled it. While loading, nothing is known about
 * its blocks, so every block in it must be treated as protected.
 *
 * Added to sections by [net.civhorizons.horizons.reinforcement.system.EnsureReinforcementSectionSystem].
 *
 * Not thread safe. Only touch this on the world thread.
 */
class BlockReinforcementSection(var state: State = State.LOADING) : Component<ChunkStore> {

    enum class State {
        LOADING,
        READY,
    }

    private var reinforcements: Short2ObjectMap<BlockReinforcement>? = null

    val size: Int get() = reinforcements?.size ?: 0

    val isLoading: Boolean get() = state == State.LOADING

    fun isEmpty(): Boolean = reinforcements == null

    /**
     * The reinforcement on the block at world coordinates [x], [y], [z], which must be inside this section.
     */
    operator fun get(x: Int, y: Int, z: Int): BlockReinforcement? = reinforcements?.get(key(x, y, z))

    fun put(x: Int, y: Int, z: Int, reinforcement: BlockReinforcement) {
        val map = reinforcements ?: Short2ObjectOpenHashMap<BlockReinforcement>().also { reinforcements = it }
        map.put(key(x, y, z), reinforcement)
    }

    fun remove(x: Int, y: Int, z: Int): BlockReinforcement? {
        val map = reinforcements ?: return null
        val removed = map.remove(key(x, y, z))
        if (map.isEmpty()) reinforcements = null
        return removed
    }

    fun forEach(action: (index: Int, reinforcement: BlockReinforcement) -> Unit) {
        reinforcements?.short2ObjectEntrySet()?.forEach { action(it.shortKey.toInt(), it.value) }
    }

    /**
     * Replace the contents with what was loaded, keyed by world position, and mark the section ready.
     */
    fun fill(entries: Map<BlockPos, BlockReinforcement>) {
        reinforcements = null
        entries.forEach { (pos, reinforcement) -> put(pos.x, pos.y, pos.z, reinforcement) }
        state = State.READY
    }

    override fun clone(): BlockReinforcementSection = BlockReinforcementSection(state).also { copy ->
        reinforcements?.let { map ->
            copy.reinforcements = Short2ObjectOpenHashMap<BlockReinforcement>(map.size).apply {
                map.short2ObjectEntrySet().forEach { put(it.shortKey, it.value.copy()) }
            }
        }
    }

    private companion object {
        fun key(x: Int, y: Int, z: Int): Short = ChunkUtil.indexBlock(x, y, z).toShort()
    }
}

/**
 * A block position in world coordinates.
 */
data class BlockPos(val x: Int, val y: Int, val z: Int)

/**
 * One reinforced block.
 *
 * @param group the group that owns it. The group may since have been deleted; nobody can act through it then.
 * @param material the item id it was reinforced with.
 * @param health strength left, in full-block breaks. It never regenerates.
 * @param maxHealth the material's strength when it was applied, so later config changes don't rescale old blocks.
 * @param blockId the block type it was applied to, for display.
 * @param createdAt epoch milliseconds when it was applied.
 */
data class BlockReinforcement(
    var group: UUID = UUID(0, 0),
    var material: String = "",
    var health: Float = 0f,
    var maxHealth: Float = 0f,
    var blockId: String = "",
    var createdAt: Long = 0L,
)
