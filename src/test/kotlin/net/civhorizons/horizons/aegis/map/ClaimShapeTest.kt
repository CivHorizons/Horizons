package net.civhorizons.horizons.aegis.map

import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import java.time.Duration
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class ClaimShapeTest {

    private val font = LabelFont.load()
    private val left = ClaimArea(0, 0, 9, 9)

    private fun shapes(vararg areas: ClaimArea) = ClaimShape.merge("Icenia", areas.toList()).map { it.areas }

    @Test
    fun `fields side by side or overlapping are one shape`() {
        val beside = ClaimArea(10, 5, 19, 14)
        val overlapping = ClaimArea(15, 0, 30, 9)

        assertEquals(listOf(setOf(left, beside, overlapping)), shapes(left, overlapping, beside))
    }

    @Test
    fun `fields with a gap between them, or that only meet at a corner, are separate`() {
        assertEquals(2, shapes(left, ClaimArea(11, 0, 19, 9)).size)
        assertEquals(2, shapes(left, ClaimArea(10, 10, 19, 19)).size)
    }

    @Test
    fun `room goes across fields that line up`() {
        val shape = ClaimShape("Icenia", setOf(left, ClaimArea(10, 0, 19, 9)))
        assertEquals(ClaimArea(0, 0, 19, 9), shape.bestRoom { it.width.toDouble() })
    }

    @Test
    fun `room is never over a notch`() {
        // An L: a tall part on the left, with a long foot
        val shape = ClaimShape("Icenia", setOf(ClaimArea(0, 0, 9, 39), ClaimArea(0, 30, 59, 39)))
        assertEquals(ClaimArea(0, 30, 59, 39), shape.bestRoom { it.width.toDouble() })
        assertEquals(ClaimArea(0, 0, 9, 39), shape.bestRoom { it.depth.toDouble() })
    }

    @Test
    fun `the best room matches trying every rectangle`() {
        val random = Random(1)
        repeat(200) {
            val areas = List(6) {
                val x = random.nextInt(12)
                val z = random.nextInt(12)
                ClaimArea(x, z, x + random.nextInt(6), z + random.nextInt(6))
            }
            ClaimShape.merge("Icenia", areas).forEach { shape ->
                val score = { room: ClaimArea -> minOf(room.width / 3.0, room.depth.toDouble()) }
                val found = shape.bestRoom(score)
                val best = everyRoom(shape).maxOf(score)
                assertEquals(true, isInside(shape, found), "$found isn't inside $shape")
                assertEquals(best, score(found), "$found in $shape")
            }
        }
    }

    @Test
    fun `hundreds of fields that don't line up are quick`() {
        val areas = List(400) { ClaimArea.around(it * 3, it * 7 % 401, 64) }
        assertTimeoutPreemptively(Duration.ofSeconds(2)) {
            ClaimLabel.bestRoom(ClaimShape.merge("Icenia", areas).single(), font)
        }
    }

    private fun everyRoom(shape: ClaimShape): List<ClaimArea> = buildList {
        for (minX in 0..17) for (maxX in minX..17) for (minZ in 0..17) for (maxZ in minZ..17) {
            ClaimArea(minX, minZ, maxX, maxZ).takeIf { isInside(shape, it) }?.let(::add)
        }
    }

    private fun isInside(shape: ClaimShape, room: ClaimArea) =
        (room.minX..room.maxX).all { x -> (room.minZ..room.maxZ).all { z -> shape.contains(x, z) } }
}
