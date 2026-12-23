package net.civhorizons.horizons.world.pregeneration

import com.hypixel.hytale.math.util.ChunkUtil
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PregenerationAreaTest {

    @Test
    fun `holds exactly the columns with a block in the circle`() {
        val radius = 100
        val expected = mutableSetOf<Long>()
        for (x in -200..200) {
            for (z in -200..200) {
                if (x * x + z * z <= radius * radius) {
                    expected += ChunkUtil.indexChunk(Math.floorDiv(x, 32), Math.floorDiv(z, 32))
                }
            }
        }

        val columns = PregenerationArea(radius).columns()

        assertEquals(expected, columns.toSet())
        assertEquals(expected.size, columns.size)
    }

    @Test
    fun `starts at the centre and works outwards`() {
        val distances = PregenerationArea(500).columns().map { index ->
            fun nearest(chunk: Int) = if (chunk >= 0) chunk * 32 else chunk * 32 + 31
            hypot(
                nearest(ChunkUtil.xOfChunkIndex(index)).toDouble(),
                nearest(ChunkUtil.zOfChunkIndex(index)).toDouble(),
            )
        }

        assertEquals(0.0, distances.first())
        assertEquals(distances.sorted(), distances)
    }

    @Test
    fun `a radius of 0 is the column at the centre`() {
        assertContentEquals(longArrayOf(ChunkUtil.indexChunk(0, 0)), PregenerationArea(0).columns())
    }

    @Test
    fun `refuses a radius out of range`() {
        assertFailsWith<IllegalArgumentException> { PregenerationArea(-1) }
        assertFailsWith<IllegalArgumentException> { PregenerationArea(PregenerationArea.MAX_RADIUS + 1) }
    }
}
