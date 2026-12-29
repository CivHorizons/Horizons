package net.civhorizons.horizons.util

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RepeatLimitTest {

    private var time = 0L
    private val limit = RepeatLimit<String, String>(intervalNanos = 10) { time }

    @Test
    fun `a repeat is held back until the interval has passed since the last one sent`() {
        assertTrue(limit.allows("Ann", "locked"))
        time = 6
        assertFalse(limit.allows("Ann", "locked"))
        // Held back repeats don't push the next one further away
        time = 10
        assertTrue(limit.allows("Ann", "locked"))
    }

    @Test
    fun `something else, or someone else, isn't held back`() {
        assertTrue(limit.allows("Ann", "locked"))
        assertTrue(limit.allows("Ann", "out of iron"))
        assertTrue(limit.allows("Ben", "out of iron"))
    }
}
