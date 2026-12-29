package net.civhorizons.horizons.surveillance.data

import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.model.SurveillanceBlock
import net.civhorizons.horizons.surveillance.model.SurveillanceChange
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.util.BlockKey
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class SurveillanceListingTest {

    private val world = UUID.randomUUID()
    private val group = UUID.randomUUID()
    private val otherGroup = UUID.randomUUID()

    private fun block(name: String, owner: UUID = group) = SurveillanceBlock(
        UUID.randomUUID(), SurveillanceKind.SENTRY, owner, name, 0L, 0L,
    )

    private fun key(x: Int) = BlockKey(world, x, 64, 0)

    private fun listed(x: Int, block: SurveillanceBlock) = ListedBlock(world, key(x).pos, block)

    @Test
    fun `blocks not saved yet are listed, and removed ones are not`() {
        val saved = block("Saved")
        val gone = block("Gone")
        val renamedBefore = block("Old name")
        val renamed = renamedBefore.copy(name = "New name")
        val placed = block("Placed")
        val captured = block("Captured", owner = otherGroup)
        val rows = listOf(listed(1, saved), listed(2, gone), listed(3, renamedBefore), listed(5, block("Lost")))

        val result = SurveillanceService.withPending(
            rows,
            mapOf(
                key(2) to SurveillanceChange.Delete,
                key(3) to SurveillanceChange.Upsert(renamed),
                key(4) to SurveillanceChange.Upsert(placed),
                // Now another group's, which the player can't see
                key(5) to SurveillanceChange.Upsert(captured),
            ),
            setOf(group),
        )

        assertEquals(listOf("New name", "Placed", "Saved"), result.map { it.block.name })
        assertEquals(key(4).pos, result.single { it.block == placed }.pos)
    }
}
