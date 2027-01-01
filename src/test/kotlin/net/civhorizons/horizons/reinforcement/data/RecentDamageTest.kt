package net.civhorizons.horizons.reinforcement.data

import net.civhorizons.horizons.util.BlockKey
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentDamageTest {

    private var time = 0L
    private val damage = RecentDamage(delaySeconds = 30f) { time }
    private val key = BlockKey(UUID.randomUUID(), 1, 2, 3)

    private fun pass(seconds: Int) {
        time += seconds * 1_000_000_000L
    }

    @Test
    fun `the delay runs from the last hit`() {
        damage.record(key)
        pass(29)
        damage.record(key)
        pass(29)
        assertTrue(key in damage)
        pass(1)
        assertFalse(key in damage)
    }

    @Test
    fun `hits elsewhere don't shorten or extend it`() {
        val other = key.copy(x = 9)
        damage.record(key)
        pass(20)
        damage.record(other)
        assertTrue(key in damage)
        pass(10)
        // Clears out what has run its course
        damage.record(other)
        assertFalse(key in damage)
        pass(29)
        assertTrue(other in damage)
    }

    @Test
    fun `a delay of zero turns it off`() {
        val off = RecentDamage(delaySeconds = 0f) { time }
        off.record(key)
        assertFalse(key in off)
    }
}
