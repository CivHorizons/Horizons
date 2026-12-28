package net.civhorizons.horizons.reinforcement.connected

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.connectedblocks.ConnectedBlocksUtil.ConnectedBlockResult
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.reinforcement.ReinforcementStore
import net.civhorizons.horizons.reinforcement.component.Protection
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.footprint
import net.civhorizons.horizons.util.resend
import org.joml.Vector3i
import java.util.Optional

/**
 * [change], or nothing if it would make the [current] block at [position] take space from a reinforced one, or give up
 * its own space while it is reinforced. Whoever caused the change isn't known, so that goes for the reinforcement's own
 * group too.
 */
internal fun ReinforcementStore.unlessReinforced(
    grid: ChunkGrid,
    position: Vector3i,
    current: BlockType,
    rotation: Int,
    change: Optional<ConnectedBlockResult>,
): Optional<ConnectedBlockResult> {
    val changed = change.map { it.changedFrom(current, rotation, position) }.orElse(emptySet())
    // The game loads a section to grow into it, but there's no telling what is reinforced there before it does
    if (changed.all { grid.blocksAt(it) != null && protectionAt(grid, it.x, it.y, it.z) == Protection.NONE }) {
        return change
    }

    // The player who caused it may already see it
    grid.resend(position)
    changed.forEach(grid::resend)
    return Optional.empty()
}

/**
 * Every position that would hold something else than it does while the [current] block stands at [position].
 */
private fun ConnectedBlockResult.changedFrom(current: BlockType, rotation: Int, position: Vector3i): Set<Vector3i> {
    val before = current.footprint(position, rotation)
    val after = footprint(blockTypeKey(), position, rotationIndex())
    return buildSet {
        addAll(after - before)
        addAll(before - after)
        // Blocks split off from this one, so they can stand where it does now
        additionalConnectedBlocks.forEach { (offset, block) ->
            addAll(footprint(block.left(), Vector3i(position).add(offset), block.rightInt()))
        }
    }
}

private fun footprint(blockId: String, position: Vector3i, rotation: Int): Set<Vector3i> =
    BlockType.getAssetMap().getAsset(blockId)?.footprint(position, rotation) ?: setOf(position)
