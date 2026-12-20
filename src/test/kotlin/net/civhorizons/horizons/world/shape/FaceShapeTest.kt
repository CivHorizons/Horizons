package net.civhorizons.horizons.world.shape

import kotlin.test.Test
import kotlin.test.assertEquals

class FaceShapeTest {

    @Test
    fun `an uncovered block is open`() {
        assertEquals(FaceShape.OPEN, FaceShape.stateFor(emptySet()))
    }

    @Test
    fun `covered faces are named in a fixed order`() {
        val covered = setOf(BlockFace.DOWN, BlockFace.UP, BlockFace.SOUTH, BlockFace.NORTH)
        assertEquals("Covered_NSUD", FaceShape.stateFor(covered))
        assertEquals("Covered_NESWUD", FaceShape.stateFor(BlockFace.entries.toSet()))
    }

    @Test
    fun `there is one covered state for every combination of faces`() {
        assertEquals(63, FaceShape.coveredStates.size)
        assertEquals(63, FaceShape.coveredStates.toSet().size)
    }
}
