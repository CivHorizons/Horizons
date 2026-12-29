package net.civhorizons.horizons.aegis.map

import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.protocol.packets.worldmap.MapImage
import com.hypixel.hytale.server.core.universe.world.chunk.palette.BitFieldArr
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap

/**
 * Draws claims on the map's pictures: the land colored, a stronger line along each shape's edge, and its name.
 *
 * Safe to use from any thread.
 */
class ClaimPainter(
    val shapes: Set<ClaimShape>, val labels: List<ClaimLabel>, private val pictures: LabelPictures,
) {

    /**
     * A copy of [image], the picture of the chunk at [chunkX], [chunkZ], with the claims drawn on it. [image] itself
     * is shared between players and never changed.
     */
    @Suppress("ReturnCount")
    fun paint(image: MapImage, chunkX: Int, chunkZ: Int): MapImage {
        val palette = image.palette ?: return image
        val packed = image.packedIndices ?: return image
        // Shapes right beside the chunk matter to the edges in it
        val near = shapes.filter { shape -> shape.areas.any { it.grown(1).reachesChunk(chunkX, chunkZ) } }
        if (near.isEmpty()) return image

        val scale = image.width / ChunkUtil.SIZE
        val strengths = strengths(chunkX, chunkZ, near)
        val names = labels.filter { it.area.reachesChunk(chunkX, chunkZ) }.map {
            Placed(pictures.of(it, scale), it.area.minX * scale, it.area.minZ * scale)
        }
        val pixels = image.width * image.height
        val source = BitFieldArr(image.bitsPerIndex.toInt(), pixels).apply { set(packed) }

        val colors = Int2IntOpenHashMap().apply { defaultReturnValue(-1) }
        val indices = IntArray(pixels) { pixel ->
            val x = pixel % image.width
            val z = pixel / image.width
            var color = palette[source[pixel]]
            // Transparent stays as it is: there is no land there
            if (color and OPAQUE != 0) {
                color = blend(color, CLAIM, strengths[z / scale * ChunkUtil.SIZE + x / scale])
                names.forEach { color = it.over(color, chunkX * image.width + x, chunkZ * image.height + z) }
            }
            val index = colors.putIfAbsent(color, colors.size)
            if (index < 0) colors.size - 1 else index
        }

        val bits = bitsFor(colors.size)
        val target = BitFieldArr(bits, pixels)
        indices.forEachIndexed(target::set)
        val used = IntArray(colors.size)
        colors.int2IntEntrySet().forEach { used[it.intValue] = it.intKey }
        return MapImage(image.width, image.height, used, bits.toByte(), target.get())
    }

    /**
     * How strongly to color each block of the chunk, by row. Shapes that overlap each keep their edge. Where a
     * subgroup's land is taken out of a shape, only the subgroup's has one, or the line would be twice as thick.
     */
    private fun strengths(chunkX: Int, chunkZ: Int, shapes: List<ClaimShape>): FloatArray {
        val strengths = FloatArray(ChunkUtil.SIZE * ChunkUtil.SIZE)
        val startX = (chunkX shl ChunkUtil.BITS) - 1
        val startZ = (chunkZ shl ChunkUtil.BITS) - 1
        val insides = shapes.associateWith { inside(it, startX, startZ) }
        insides.forEach { (shape, inside) ->
            val below = insides.filterKeys { it.isBelow(shape) }.values
            for (z in 1..ChunkUtil.SIZE) for (x in 1..ChunkUtil.SIZE) {
                val here = z * GRID + x
                if (!inside[here]) continue
                val isEdge = AROUND.any { !inside[here + it] && below.none { sub -> sub[here + it] && !sub[here] } }
                val at = (z - 1) * ChunkUtil.SIZE + x - 1
                strengths[at] = maxOf(strengths[at], if (isEdge) EDGE else FILL)
            }
        }
        return strengths
    }

    /**
     * Which blocks of a chunk and the row around it are in [shape], by row. It starts at [startX], [startZ].
     */
    private fun inside(shape: ClaimShape, startX: Int, startZ: Int) = BooleanArray(GRID * GRID).also { inside ->
        shape.areas.forEach { area ->
            val from = maxOf(area.minX - startX, 0)
            val to = minOf(area.maxX - startX, GRID - 1)
            if (from > to) return@forEach
            for (z in maxOf(area.minZ - startZ, 0)..minOf(area.maxZ - startZ, GRID - 1)) {
                inside.fill(true, z * GRID + from, z * GRID + to + 1)
            }
        }
    }

    private class Placed(val picture: LabelPictures.Picture, val x: Int, val z: Int) {

        fun over(color: Int, pixelX: Int, pixelZ: Int): Int {
            val dx = pixelX - x
            val dz = pixelZ - z
            if (dx !in 0 until picture.width || dz !in 0 until picture.height) return color
            val at = dz * picture.width + dx
            val outlined = blend(color, LINE, picture.line[at] / LabelPictures.LEVELS * LINE_STRENGTH)
            return blend(outlined, TEXT, picture.fill[at] / LabelPictures.LEVELS)
        }
    }

    companion object {
        // RGBA, as map pictures are
        private const val CLAIM = 0x3da5ffff
        private const val TEXT = -1
        private const val LINE = 0x0b1a2eff
        private const val OPAQUE = 0xff

        private const val FILL = 0.35f
        private const val EDGE = 0.85f
        private const val LINE_STRENGTH = 0.8f

        // A chunk and one block around it, to find edges with
        private const val GRID = ChunkUtil.SIZE + 2

        // From a block to the eight around it
        private val AROUND = intArrayOf(-GRID - 1, -GRID, -GRID + 1, -1, 1, GRID - 1, GRID, GRID + 1)

        /**
         * [color] with [share] of [over] mixed in. It keeps its own transparency.
         */
        @Suppress("MagicNumber")
        private fun blend(color: Int, over: Int, share: Float): Int {
            if (share <= 0f) return color
            fun channel(shift: Int): Int {
                val from = color ushr shift and 0xff
                val to = over ushr shift and 0xff
                return (from + (to - from) * share).toInt() shl shift
            }
            return channel(24) or channel(16) or channel(8) or (color and 0xff)
        }

        // The index sizes the game's own map pictures use
        @Suppress("MagicNumber")
        private fun bitsFor(colors: Int): Int = when {
            colors <= 1 shl 4 -> 4
            colors <= 1 shl 8 -> 8
            colors <= 1 shl 12 -> 12
            else -> 16
        }
    }
}
