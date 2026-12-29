package net.civhorizons.horizons.aegis.map

import com.hypixel.hytale.math.util.ChunkUtil

/**
 * A rectangle of land in block coordinates, edges included.
 */
data class ClaimArea(val minX: Int, val minZ: Int, val maxX: Int, val maxZ: Int) {

    val width get() = maxX - minX + 1
    val depth get() = maxZ - minZ + 1

    fun contains(x: Int, z: Int): Boolean = x in minX..maxX && z in minZ..maxZ

    /**
     * True if the two overlap or lie side by side. Meeting only at a corner doesn't count.
     */
    fun touches(other: ClaimArea): Boolean {
        val gapX = maxOf(minX, other.minX) - minOf(maxX, other.maxX)
        val gapZ = maxOf(minZ, other.minZ) - minOf(maxZ, other.maxZ)
        return gapX <= 1 && gapZ <= 1 && (gapX <= 0 || gapZ <= 0)
    }

    fun overlaps(other: ClaimArea): Boolean =
        minX <= other.maxX && other.minX <= maxX && minZ <= other.maxZ && other.minZ <= maxZ

    /**
     * It and the blocks around it, [blocks] wide.
     */
    fun grown(blocks: Int) = ClaimArea(minX - blocks, minZ - blocks, maxX + blocks, maxZ + blocks)

    fun reachesChunk(chunkX: Int, chunkZ: Int): Boolean =
        chunkX in (minX shr ChunkUtil.BITS)..(maxX shr ChunkUtil.BITS) &&
            chunkZ in (minZ shr ChunkUtil.BITS)..(maxZ shr ChunkUtil.BITS)

    /**
     * The index of every chunk it reaches into.
     */
    fun chunks(): List<Long> = ((minX shr ChunkUtil.BITS)..(maxX shr ChunkUtil.BITS)).flatMap { x ->
        ((minZ shr ChunkUtil.BITS)..(maxZ shr ChunkUtil.BITS)).map { z -> ChunkUtil.indexChunk(x, z) }
    }

    companion object {
        fun around(x: Int, z: Int, radius: Int) = ClaimArea(x - radius, z - radius, x + radius, z + radius)
    }
}
