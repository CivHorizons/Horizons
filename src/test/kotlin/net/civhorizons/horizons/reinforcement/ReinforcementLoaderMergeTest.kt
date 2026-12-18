package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.reinforcement.component.BlockPos
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class ReinforcementLoaderMergeTest {

    private val group = UUID.randomUUID()
    private fun reinforcement(health: Float) = BlockReinforcement(group, "Iron", health, 10f, "Rock_Stone", 0L)

    @Test
    fun `unsaved changes win over database rows`() {
        val rows = mapOf(
            BlockPos(0, 0, 0) to reinforcement(10f),
            BlockPos(1, 0, 0) to reinforcement(10f),
            BlockPos(2, 0, 0) to reinforcement(10f),
        )
        val pending = mapOf(
            BlockPos(0, 0, 0) to ReinforcementChange.Upsert(reinforcement(3f)),
            BlockPos(1, 0, 0) to ReinforcementChange.Delete,
            BlockPos(5, 0, 0) to ReinforcementChange.Upsert(reinforcement(7f)),
        )

        assertEquals(
            mapOf(
                BlockPos(0, 0, 0) to reinforcement(3f),
                BlockPos(2, 0, 0) to reinforcement(10f),
                BlockPos(5, 0, 0) to reinforcement(7f),
            ),
            ReinforcementLoader.merge(rows, pending),
        )
    }
}
