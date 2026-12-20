package net.civhorizons.horizons.world.shape

import com.hypixel.hytale.protocol.BlockMaterial
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import org.joml.Vector3i
import java.util.concurrent.ConcurrentHashMap

/**
 * Gives registered blocks the shape for their neighbours: a face against a solid block takes the covered look, an
 * open face the open look. See [FaceShape] for the states such a block defines.
 *
 * Only placements and breaks reshape a block, so a neighbour changed by something else (fluids, physics, commands)
 * leaves the old shape until the next change nearby.
 */
class BlockShaper {

    private val shaped: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * Shape the blocks [blockIds] by their neighbours. Pass base blocks, not states.
     */
    fun register(vararg blockIds: String) {
        shaped.addAll(blockIds)
    }

    /**
     * After the block at [position] changed, reshape it and its neighbours, if they are shaped blocks. Waits for the
     * next world tick, so the change has happened.
     */
    fun reshapeAround(grid: ChunkGrid, position: Vector3i) {
        if (shaped.isEmpty()) return
        val (x, y, z) = Triple(position.x, position.y, position.z)
        grid.world.execute {
            reshape(grid, x, y, z)
            // The blocks whose faces touch it
            BlockFace.entries.forEach { reshape(grid, x - it.dx, y - it.dy, z - it.dz) }
        }
    }

    @Suppress("ReturnCount")
    private fun reshape(grid: ChunkGrid, x: Int, y: Int, z: Int) {
        val sectionRef = grid.getChunkSectionReferenceAtBlock(x, y, z)?.takeIf { it.isValid } ?: return
        val current = blockAt(grid, x, y, z) ?: return
        val baseId = baseBlockId(current.id) ?: return
        if (baseId !in shaped) return
        val base = BlockType.getAssetMap().getAsset(baseId) ?: return

        val covered = BlockFace.entries.filter { isSolid(blockAt(grid, x + it.dx, y + it.dy, z + it.dz)) }.toSet()
        val state = FaceShape.stateFor(covered)
        val currentState = if (current.isState) base.getStateForBlock(current) else FaceShape.OPEN
        if (state == currentState) return
        BlockOperations.setBlockInteractionState(grid, sectionRef, x, y, z, current, state, false)
    }

    private fun blockAt(grid: ChunkGrid, x: Int, y: Int, z: Int): BlockType? {
        val blocks = grid.getChunkSectionReferenceAtBlock(x, y, z)
            ?.takeIf { it.isValid }
            ?.let { grid.store.getComponent(it, BlockSection.getComponentType()) }
        return blocks?.let { BlockType.getAssetMap().getAsset(it.get(x, y, z)) }
    }

    private fun isSolid(type: BlockType?): Boolean =
        type != null && type.id != BlockType.EMPTY_KEY && type.material == BlockMaterial.Solid
}

/**
 * The block that [blockId] is a state of, such as a shaped block in one of its shapes. Other blocks are themselves.
 */
fun baseBlockId(blockId: String?): String? {
    val type = blockId?.let { BlockType.getAssetMap().getAsset(it) } ?: return blockId
    return if (type.isState) type.item?.id ?: blockId else blockId
}
