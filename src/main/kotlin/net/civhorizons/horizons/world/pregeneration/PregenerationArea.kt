package net.civhorizons.horizons.world.pregeneration

import com.hypixel.hytale.math.util.ChunkUtil

/**
 * The chunk columns with any block within [radius] blocks of 0,0.
 */
class PregenerationArea(val radius: Int) {

    init {
        require(radius in 0..MAX_RADIUS) { "Radius $radius is not between 0 and $MAX_RADIUS" }
    }

    /**
     * Their chunk indexes, nearest first.
     */
    fun columns(): LongArray {
        val reach = radius.toLong() * radius
        val range = ChunkUtil.chunkCoordinate(-radius)..ChunkUtil.chunkCoordinate(radius)
        val columns = mutableListOf<Column>()
        for (x in range) {
            for (z in range) {
                val distance = square(nearestBlock(x)) + square(nearestBlock(z))
                if (distance <= reach) columns += Column(ChunkUtil.indexChunk(x, z), distance)
            }
        }
        columns.sortBy { it.distance }
        return LongArray(columns.size) { columns[it].index }
    }

    private class Column(val index: Long, val distance: Long)

    companion object {
        // Over a million columns
        const val MAX_RADIUS = 20_000

        // The block of a chunk nearest to 0 along one axis
        private fun nearestBlock(chunk: Int): Int {
            val first = chunk * ChunkUtil.SIZE
            return 0.coerceIn(first, first + ChunkUtil.SIZE_MINUS_1)
        }

        private fun square(value: Int): Long = value.toLong() * value
    }
}
