package net.civhorizons.horizons.reinforcement.connected

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.connectedblocks.ConnectedBlocksUtil.ConnectedBlockResult
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.hook.ReinforcementGuard
import net.civhorizons.horizons.util.footprint
import net.civhorizons.horizons.util.notifyRefusal
import net.civhorizons.horizons.util.resend
import org.joml.Vector3i
import java.util.Optional

/**
 * [change], or nothing if it would make the [current] block at [position] take space from a reinforced one, give up its
 * own space while it is reinforced, reinforce a space that was hit recently, or grow where a [ReinforcementGuard] stops
 * it. Only a member placing a block that [Joining] allows gets past the first two.
 */
internal fun ReinforcementService.guardGrowth(
    grid: ChunkGrid,
    position: Vector3i,
    current: BlockType,
    rotation: Int,
    change: Optional<ConnectedBlockResult>,
): Optional<ConnectedBlockResult> {
    val changed = change.map { it.changedFrom(current, rotation, position) }.orElse(emptySet())
    // The game loads a section to grow into it, but there's no telling what is reinforced there before it does
    val isClear = store.isClear(grid, changed)
    val joining = change.filter { !isClear }
        .map { Joining.of(this, grid, position, current, rotation, it) }
        .orElse(null)
    if (isClear || joining != null) {
        val builder = builders.current
        // The one left afterwards might be at full strength, or take one over that is
        val refusal = joining?.let { repairRefusal(grid, change.get().footprint(position)) }
            ?: growthRefusal(grid, position, changed - current.footprint(position, rotation), builder?.uuid)
        if (refusal == null) {
            joining?.carryOver()
            return change
        }
        builder?.notifyRefusal(refusal)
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
    val after = footprint(position)
    return buildSet {
        addAll(after - before)
        addAll(before - after)
        // Blocks split off from this one, so they can stand where it does now
        additionalConnectedBlocks.forEach { (offset, block) ->
            addAll(footprint(block.left(), Vector3i(position).add(offset), block.rightInt()))
        }
    }
}

/**
 * Every position the changed block itself covers when it stands at [position].
 */
internal fun ConnectedBlockResult.footprint(position: Vector3i): Set<Vector3i> =
    footprint(blockTypeKey(), position, rotationIndex())

private fun footprint(blockId: String, position: Vector3i, rotation: Int): Set<Vector3i> =
    BlockType.getAssetMap().getAsset(blockId)?.footprint(position, rotation) ?: setOf(position)
