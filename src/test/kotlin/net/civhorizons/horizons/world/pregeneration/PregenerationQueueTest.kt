package net.civhorizons.horizons.world.pregeneration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class PregenerationQueueTest {

    private var now = 0L

    private fun queue(columns: Int, saved: Set<Long> = emptySet()) =
        PregenerationQueue(LongArray(columns) { it.toLong() }, saved) { now }

    private fun pass(seconds: Int) {
        now += seconds.seconds.inWholeNanoseconds
    }

    @Test
    fun `gives out unsaved columns in order, once each`() {
        val queue = queue(5, saved = setOf(1, 3, 99))

        assertEquals(listOf(0L, 2L, 4L), generateSequence { queue.next() }.toList())
        assertTrue(queue.isEmpty())
        assertEquals(2, queue.progress().existing)
    }

    @Test
    fun `counts what is done, failed and left`() {
        val queue = queue(10, saved = setOf(0, 1))
        repeat(3) { queue.generated() }
        queue.failed()

        val progress = queue.progress()

        assertEquals(5, progress.done)
        assertEquals(1, progress.failed)
        assertEquals(4, progress.remaining)
        assertEquals(50.0, progress.percent)
    }

    @Test
    fun `lost columns count as failed`() {
        val queue = queue(3)
        repeat(3) { queue.generated() }
        queue.lost(1)

        assertEquals(2, queue.progress().generated)
        assertEquals(1, queue.progress().failed)
        assertEquals(0, queue.progress().remaining)
    }

    @Test
    fun `is only at 100 percent once everything is done`() {
        val queue = queue(100_000)
        repeat(99_999) { queue.generated() }
        assertEquals(99.9, queue.progress().percent)

        queue.generated()
        assertEquals(100.0, queue.progress().percent)
    }

    @Test
    fun `works out the speed and time left from the last minute`() {
        val queue = queue(1000)
        queue.sample()
        assertNull(queue.progress().perSecond)

        // Slow for a minute, then 10 a second for another
        pass(60)
        queue.sample()
        repeat(6) {
            pass(10)
            repeat(100) { queue.generated() }
            queue.sample()
        }

        assertEquals(10.0, queue.progress().perSecond)
        assertEquals(40.seconds, queue.progress().timeLeft)
    }

    @Test
    fun `has no time left to give when nothing is being generated`() {
        val queue = queue(10)
        queue.sample()
        pass(30)
        queue.sample()

        assertEquals(0.0, queue.progress().perSecond)
        assertNull(queue.progress().timeLeft)
    }
}
