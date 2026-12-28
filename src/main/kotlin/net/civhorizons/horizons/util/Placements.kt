package net.civhorizons.horizons.util

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent
import org.joml.Vector3i

/**
 * Every position the block being placed would cover, starting with the one it's placed at.
 */
fun PlaceBlockEvent.footprint(): Set<Vector3i> {
    // Items that place something other than their own block, like seeds, only place small ones
    val blockType = itemInHand?.blockKey?.let { BlockType.getAssetMap().getAsset(it) }
    return blockType?.footprint(targetBlock, rotation.index()) ?: setOf(targetBlock)
}

/**
 * Cancel the placement, and send every block it would have covered again, since the player may already see them gone.
 */
fun PlaceBlockEvent.refuse() {
    isCancelled = true
    footprint().forEach(chunkGrid::resend)
}
