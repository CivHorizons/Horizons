package net.civhorizons.horizons.reinforcement.connected

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.connectedblocks.ConnectedBlocksUtil.ConnectedBlockResult
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore.Location
import net.civhorizons.horizons.util.footprint
import net.civhorizons.horizons.util.footprintAt
import net.civhorizons.horizons.util.notifyRefusal
import org.joml.Vector3i

/**
 * A block about to take in reinforced ones beside it, such as a small chest becoming a large one with its neighbour.
 *
 * @param joined the block that grows, and is all that's left afterwards
 * @param taken the reinforced blocks that become part of it
 */
internal class Joining private constructor(
    private val service: ReinforcementService,
    private val placer: PlayerRef,
    private val joined: Location,
    private val taken: List<Location>,
    private val joinedId: String,
) {

    /**
     * Keep the joined block reinforced. One that isn't yet takes over a reinforcement from those it takes in, and the
     * material of any others goes back to the player.
     */
    fun carryOver() {
        val store = service.store
        val isReinforced = store.get(joined) != null
        if (!isReinforced) {
            store.get(taken.first())?.let { store.put(joined, it.copy(blockId = joinedId)) }
        }

        // The game changes the blocks after this, and might still not. Until it's clear, both are reinforced.
        joined.grid.world.execute {
            if (taken.all { store.locate(it.grid, it.origin)?.origin == joined.origin }) {
                val spare = taken.mapNotNull(store::remove).drop(if (isReinforced) 0 else 1)
                placer.reference?.takeIf { it.isValid }?.let { ref ->
                    spare.filter { service.refunds(it.material) }
                        .forEach { service.giveBack(ref, it.material, placer) }
                }
            } else if (!isReinforced) {
                store.remove(joined)
            }
        }
    }

    companion object {
        /**
         * What happens if the [current] block at [position] makes this [change], or null if it isn't a member joining
         * up blocks of the same kind and group.
         */
        @Suppress("ReturnCount")
        fun of(
            service: ReinforcementService,
            grid: ChunkGrid,
            position: Vector3i,
            current: BlockType,
            rotation: Int,
            change: ConnectedBlockResult,
        ): Joining? {
            val placer = service.builders.current ?: return null
            val before = current.footprint(position, rotation)
            val after = change.footprint(position)
            // One that also gives up space is turning or splitting up
            if (!after.containsAll(before) || change.additionalConnectedBlocks.isNotEmpty()) return null

            val store = service.store
            val joined = store.locate(grid, position)?.takeUnless { it.isLoading } ?: return null
            val covered = (after - before).map { cell ->
                store.locate(grid, cell)?.takeUnless { it.isLoading } ?: return null
            }
            val taken = covered.distinctBy { it.origin }.filter { store.get(it) != null }

            val groups = (taken + joined).mapNotNull { store.get(it)?.group }.distinct()
            val canJoin = groups.size == 1 && taken.all {
                it.blockType?.id == current.id && after.containsAll(grid.footprintAt(it.origin)) &&
                    service.changeRefusal(grid, it.origin, placer.uuid) == null
            }
            // The reinforcement may move into a field that stops it being there
            val refusal = if (canJoin && store.get(joined) == null) {
                service.hooks.reinforceRefusal(grid, after, placer.uuid)
            } else {
                null
            }
            refusal?.let(placer::notifyRefusal)
            return if (canJoin && refusal == null) {
                Joining(service, placer, joined, taken, change.blockTypeKey())
            } else {
                null
            }
        }
    }
}
