package net.civhorizons.horizons.world.pregeneration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.seconds

class MemoryWaitTest {

    private val wait = MemoryWait()

    private fun check(short: Boolean, second: Int) = wait.check(short, second.seconds.inWholeNanoseconds)

    @Test
    fun `lets some through every so often while memory stays short`() {
        val waited = (0..31).map { check(short = true, second = it) }

        assertEquals(listOf(15, 31), waited.indices.filter { !waited[it] })
    }

    @Test
    fun `stops waiting once there is memory, and starts afresh the next time`() {
        check(short = true, second = 0)
        assertFalse(check(short = false, second = 10))

        assertEquals(true, check(short = true, second = 11))
        assertEquals(true, check(short = true, second = 25))
        assertFalse(check(short = true, second = 26))
    }
}
