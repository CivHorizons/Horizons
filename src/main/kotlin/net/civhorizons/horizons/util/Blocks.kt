package net.civhorizons.horizons.util

import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import org.joml.Vector3i

/**
 * The section of blocks holding [position], or null if it isn't loaded.
 */
fun ChunkGrid.blocksAt(position: Vector3i): BlockSection? =
    getChunkSectionReferenceAtBlock(position.x, position.y, position.z)
        ?.takeIf { it.isValid }
        ?.let { store.getComponent(it, BlockSection.getComponentType()) }

/**
 * The block at [position], or null if it isn't loaded.
 */
fun ChunkGrid.blockTypeAt(position: Vector3i): BlockType? =
    blocksAt(position)?.let { BlockType.getAssetMap().getAsset(it.get(position.x, position.y, position.z)) }

/**
 * Every position this block covers when it stands at [position] turned by [rotation], its own included.
 */
fun BlockType.footprint(position: Vector3i, rotation: Int): Set<Vector3i> {
    val hitbox = BlockBoundingBoxes.getAssetMap().getAsset(hitboxTypeIndex) ?: return setOf(position)
    return buildSet {
        add(position)
        FillerBlockUtil.forEachFillerBlock(hitbox.get(rotation)) { x, y, z -> add(Vector3i(position).add(x, y, z)) }
    }
}

/**
 * Every position covered by the block standing at [origin], its own included.
 */
fun ChunkGrid.footprintAt(origin: Vector3i): Set<Vector3i> {
    val rotation = blocksAt(origin)?.getRotationIndex(origin.x, origin.y, origin.z) ?: return setOf(origin)
    return blockTypeAt(origin)?.footprint(origin, rotation) ?: setOf(origin)
}

/**
 * Send the block at [position] to players again, for when they may already see it changed.
 */
@Suppress("DEPRECATION")
fun ChunkGrid.resend(position: Vector3i) {
    blocksAt(position)?.invalidateBlock(position.x, position.y, position.z)
}
