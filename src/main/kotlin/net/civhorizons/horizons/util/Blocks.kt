package net.civhorizons.horizons.util

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import org.joml.Vector3i

/**
 * The section holding [position], or null if it isn't loaded.
 */
fun ChunkGrid.sectionAt(position: Vector3i): Ref<ChunkStore>? =
    getChunkSectionReferenceAtBlock(position.x, position.y, position.z)?.takeIf { it.isValid }

/**
 * The section of blocks holding [position], or null if it isn't loaded.
 */
fun ChunkGrid.blocksAt(position: Vector3i): BlockSection? =
    sectionAt(position)?.let { store.getComponent(it, BlockSection.getComponentType()) }

/**
 * The block at [position], or null if it isn't loaded.
 */
fun ChunkGrid.blockTypeAt(position: Vector3i): BlockType? =
    blocksAt(position)?.let { BlockType.getAssetMap().getAsset(it.get(position.x, position.y, position.z)) }

/**
 * Where the block at [x], [y], [z] within this section is in the world.
 */
fun ChunkSection.worldPosition(x: Int, y: Int, z: Int): Vector3i = Vector3i(
    ChunkUtil.worldCoordFromLocalCoord(this.x, x),
    ChunkUtil.worldCoordFromLocalCoord(this.y, y),
    ChunkUtil.worldCoordFromLocalCoord(this.z, z),
)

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
 * Every position the block standing at [origin] doesn't cover now, but would as [changed]. None if there is nothing for
 * it to change into, or it isn't loaded.
 */
fun ChunkGrid.spaceGained(origin: Vector3i, changed: BlockType?): Set<Vector3i> {
    val rotation = blocksAt(origin)?.getRotationIndex(origin.x, origin.y, origin.z)
    return if (rotation == null || changed == null) {
        emptySet()
    } else {
        changed.footprint(origin, rotation) - footprintAt(origin)
    }
}

/**
 * Put the [current] block at [position] in another of its states, if it has that one and is loaded.
 */
fun ChunkGrid.setState(position: Vector3i, current: BlockType, state: String) {
    val section = sectionAt(position) ?: return
    BlockOperations.setBlockInteractionState(
        this, section, position.x, position.y, position.z, current, state, false,
    )
}

/**
 * Send the block at [position] to players again, for when they may already see it changed.
 */
@Suppress("DEPRECATION")
fun ChunkGrid.resend(position: Vector3i) {
    blocksAt(position)?.invalidateBlock(position.x, position.y, position.z)
}
