package net.civhorizons.horizons.surveillance.component

import com.hypixel.hytale.component.Component
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.reinforcement.component.BlockPos
import net.civhorizons.horizons.surveillance.SurveillanceBlock

/**
 * The active Sentries and Sentinels of one loaded chunk section, by world position.
 *
 * Postgres holds them; this is the live copy for a loaded section, never saved with the chunk. Each section starts
 * [State.LOADING] and becomes [State.READY] once the loader has filled it. While loading, its blocks neither alert nor
 * log.
 *
 * A block can be reinforced, and so become active, while its section is still loading. Such changes are kept, and
 * win over what the loader brings.
 *
 * Not thread safe. Only touch this on the world thread.
 */
class SurveillanceSection(var state: State = State.LOADING) : Component<ChunkStore> {

    enum class State {
        LOADING,
        READY,
    }

    private val blocks = HashMap<BlockPos, SurveillanceBlock>()

    // Positions changed while loading
    private var changedWhileLoading: MutableSet<BlockPos>? = null

    val isLoading: Boolean get() = state == State.LOADING

    val entries: Map<BlockPos, SurveillanceBlock> get() = blocks

    operator fun get(pos: BlockPos): SurveillanceBlock? = blocks[pos]

    fun put(pos: BlockPos, block: SurveillanceBlock) {
        blocks[pos] = block
        noteChange(pos)
    }

    fun remove(pos: BlockPos): SurveillanceBlock? = blocks.remove(pos).also { noteChange(pos) }

    /**
     * Take what was loaded, keeping any change made meanwhile, and mark the section ready.
     */
    fun fill(loaded: Map<BlockPos, SurveillanceBlock>) {
        val kept = changedWhileLoading.orEmpty().associateWith { blocks[it] }
        blocks.clear()
        blocks.putAll(loaded)
        kept.forEach { (pos, block) -> if (block == null) blocks.remove(pos) else blocks[pos] = block }
        changedWhileLoading = null
        state = State.READY
    }

    private fun noteChange(pos: BlockPos) {
        if (isLoading) (changedWhileLoading ?: HashSet<BlockPos>().also { changedWhileLoading = it }).add(pos)
    }

    override fun clone(): SurveillanceSection = SurveillanceSection(state).also { copy ->
        blocks.forEach { (pos, block) -> copy.blocks[pos] = block.copy() }
        copy.changedWhileLoading = changedWhileLoading?.toHashSet()
    }
}
