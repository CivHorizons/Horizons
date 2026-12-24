package net.civhorizons.horizons.util

import com.hypixel.hytale.math.util.ChunkUtil
import java.util.UUID

/**
 * A block position in world coordinates.
 */
data class BlockPos(val x: Int, val y: Int, val z: Int)

/**
 * A chunk section's coordinates: world block coordinates shifted right by [ChunkUtil.BITS].
 */
data class SectionPos(val x: Int, val y: Int, val z: Int) {
    companion object {
        fun of(x: Int, y: Int, z: Int) = SectionPos(x shr ChunkUtil.BITS, y shr ChunkUtil.BITS, z shr ChunkUtil.BITS)
    }
}

/**
 * Where a block is, across every world.
 */
data class BlockKey(val world: UUID, val x: Int, val y: Int, val z: Int) {
    val section: SectionPos get() = SectionPos.of(x, y, z)
    val pos: BlockPos get() = BlockPos(x, y, z)
}
