package net.civhorizons.horizons.world.spawn

import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpawnCircleTest {

    private fun distances(radius: Int): List<Double> {
        val random = Random(1)
        val circle = SpawnCircle(radius)
        return List(20_000) { circle.randomColumn(random) }.map { hypot(it.x + 0.5, it.z + 0.5) }
    }

    @Test
    fun `columns stay within the radius`() {
        // A block's centre is at most 0.71 from any point in it
        assertTrue(distances(400).all { it <= 400.71 })
    }

    @Test
    fun `columns are spread evenly over the circle`() {
        val distances = distances(400)
        // Half the radius is a quarter of the area
        assertEquals(0.25, distances.count { it <= 200 }.toDouble() / distances.size, 0.02)
    }

    @Test
    fun `a radius of 0 is the column at the centre`() {
        assertEquals(BlockColumn(0, 0), SpawnCircle(0).randomColumn(Random(1)))
    }

    @Test
    fun `refuses a negative radius`() {
        assertFailsWith<IllegalArgumentException> { SpawnCircle(-1) }
    }

    @Test
    fun `distance is measured from the edge`() {
        val circle = SpawnCircle(400)
        assertEquals(0.0, circle.distanceTo(300.0, 0.0))
        assertEquals(100.0, circle.distanceTo(0.0, -500.0))
    }
}
