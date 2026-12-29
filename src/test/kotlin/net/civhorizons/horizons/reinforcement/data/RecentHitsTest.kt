package net.civhorizons.horizons.reinforcement.data

import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RecentHitsTest {

    private var time = 0L
    private val hits = RecentHits { time }
    private val player = UUID.randomUUID()
    private val reinforcement = BlockReinforcement(
        group = UUID.randomUUID(), material = "Iron", health = 8f, maxHealth = 10f, blockId = "Stone", createdAt = 0,
    )

    @Test
    fun `a hit lasts until a while after the last one`() {
        hits.record(player, "world", reinforcement)
        time = RecentHits.LASTS_NANOS - 1
        hits.record(player, "world", reinforcement)
        time += RecentHits.LASTS_NANOS - 1
        assertNotNull(hits.current(player, "world"))
        time++
        assertNull(hits.current(player, "world"))
    }

    @Test
    fun `it keeps the strength the hit left`() {
        hits.record(player, "world", reinforcement)
        reinforcement.health = 1f
        assertEquals(8f, hits.current(player, "world")?.reinforcement?.health)
    }

    @Test
    fun `it doesn't follow the player to another world`() {
        hits.record(player, "world", reinforcement)
        assertNull(hits.current(player, "other"))
    }
}
