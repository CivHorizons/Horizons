package net.civhorizons.horizons.aegis.map

import com.hypixel.hytale.protocol.packets.worldmap.MapImage
import com.hypixel.hytale.server.core.universe.world.chunk.palette.BitFieldArr
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class ClaimPainterTest {

    private val font = LabelFont.load()
    private val pictures = LabelPictures(font)

    /**
     * The picture of a chunk with [areas] drawn on it, each its own shape and without names unless [labels] has them.
     */
    private fun paint(
        image: MapImage, chunkX: Int, chunkZ: Int, areas: List<ClaimArea>, labels: List<ClaimLabel> = emptyList(),
    ) = ClaimPainter(ClaimShape.merge("Icenia", areas).toSet(), labels, pictures).paint(image, chunkX, chunkZ)


    /**
     * A picture of a chunk, whose pixels cycle through [palette].
     */
    private fun image(vararg palette: Int, scale: Int = 3, bits: Int = 4): MapImage {
        val size = CHUNK * scale
        val indices = BitFieldArr(bits, size * size)
        repeat(size * size) { indices[it] = it % palette.size }
        return MapImage(size, size, palette, bits.toByte(), indices.get())
    }

    private fun MapImage.color(x: Int, z: Int): Int {
        val indices = BitFieldArr(bitsPerIndex.toInt(), width * height).apply { set(packedIndices!!) }
        return palette!![indices[z * width + x]]
    }

    @Test
    fun `only the land inside is colored, up to the exact block`() {
        // Blocks -5 to 5, so 0 to 5 of this chunk
        val tinted = paint(image(GRASS), 0, 0, listOf(ClaimArea.around(0, 0, 5)))

        assertNotEquals(GRASS, tinted.color(0, 0))
        assertNotEquals(GRASS, tinted.color(17, 17))
        assertEquals(GRASS, tinted.color(18, 0))
        assertEquals(GRASS, tinted.color(0, 18))
        // The last block is the edge, which stands out from the rest
        assertEquals(tinted.color(15, 0), tinted.color(17, 0))
        assertNotEquals(tinted.color(14, 0), tinted.color(15, 0))
    }

    @Test
    fun `chunks left of and above the center are colored too`() {
        val tinted = paint(image(GRASS), -1, -1, listOf(ClaimArea.around(0, 0, 5)))

        assertEquals(GRASS, tinted.color(26 * 3, 95))
        assertNotEquals(GRASS, tinted.color(27 * 3, 95))
    }

    @Test
    fun `overlapping claims have no edge between them`() {
        val areas = listOf(ClaimArea(-50, -50, 10, 50), ClaimArea(8, -50, 60, 50))
        val tinted = paint(image(GRASS), 0, 0, areas)

        assertEquals(1, (0 until tinted.width).map { tinted.color(it, 40) }.distinct().size)
    }

    @Test
    fun `land of two groups that overlaps keeps both edges`() {
        val shapes = setOf(
            ClaimShape("Icenia", setOf(ClaimArea(-50, -50, 10, 50))),
            ClaimShape("Rivals", setOf(ClaimArea(8, -50, 60, 50))),
        )
        val tinted = ClaimPainter(shapes, emptyList(), pictures).paint(image(GRASS), 0, 0)

        assertEquals(tinted.color(8 * 3, 40), tinted.color(10 * 3, 40))
        assertNotEquals(tinted.color(9 * 3, 40), tinted.color(10 * 3, 40))
    }

    @Test
    fun `where a subgroup's land is taken out there is one line, also between chunks`() {
        // The subgroup starts at a chunk's first block, so the last block of its parent's land is in the chunk before
        val shapes = GroupLand.shapes(
            listOf(
                GroupLand("Icenia", setOf(ClaimArea(-50, -50, 50, 50)), emptySet()),
                GroupLand("Icenia/Keep", emptySet(), setOf(ClaimArea(0, -50, 60, 50))),
            ),
        ).flatten().toSet()
        val painter = ClaimPainter(shapes, emptyList(), pictures)
        val parent = painter.paint(image(GRASS), -1, 0)
        val sub = painter.paint(image(GRASS), 0, 0)

        assertEquals(parent.color(40, 40), parent.color(95, 40))
        assertNotEquals(sub.color(40, 40), sub.color(0, 40))
    }

    @Test
    fun `a name is drawn in white, across chunks`() {
        val area = ClaimArea(-64, -64, 64, 64)
        val label = ClaimLabel.place(listOf(ClaimShape("Icenia", setOf(area))), font).single()

        assertEquals("Icenia", label.text)
        for (chunkX in listOf(-1, 0)) {
            val tinted = paint(image(GRASS), chunkX, 0, listOf(area), listOf(label))
            assertEquals(true, WHITE in tinted.palette!!)
        }
        assertEquals(false, WHITE in paint(image(GRASS), -2, -2, listOf(area), listOf(label)).palette!!)
    }

    @Test
    fun `the shared picture isn't changed, and one out of reach is passed on`() {
        val image = image(GRASS, WATER)
        val before = image.packedIndices!!.copyOf()

        paint(image, 0, 0, listOf(ClaimArea.around(0, 0, 5)))
        assertContentEquals(intArrayOf(GRASS, WATER), image.palette)
        assertContentEquals(before, image.packedIndices)
        assertSame(image, paint(image, 3, 0, listOf(ClaimArea.around(0, 0, 5))))
    }

    @Test
    fun `a picture keeps its colors when the extra ones need bigger indices`() {
        val palette = IntArray(16) { (it * 16 shl 24) or 0xff }
        val image = image(*palette)
        val tinted = paint(image, 0, 0, listOf(ClaimArea.around(0, 0, 5)))

        assertEquals(8, tinted.bitsPerIndex.toInt())
        for (x in 18 until 96) assertEquals(image.color(x, 50), tinted.color(x, 50))
    }

    @Test
    fun `places without land stay transparent`() {
        val tinted = paint(image(VOID), 0, 0, listOf(ClaimArea.around(0, 0, 50)))
        assertEquals(VOID, tinted.color(0, 0))
    }

    private companion object {
        const val CHUNK = 32
        const val GRASS = 0x4c8a2fff
        const val WATER = 0x2040a0ff
        const val WHITE = -1
        const val VOID = 0x00000000
    }
}
