package net.civhorizons.horizons.world.pregeneration

import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.DurationUnit

/**
 * How far a pregeneration has come, in chunk columns.
 */
data class PregenerationProgress(
    val total: Int,
    // Saved before this run started
    val existing: Int,
    val generated: Int,
    val failed: Int,
    // Generated each second, over the last minute. Null until there is enough to go by.
    val perSecond: Double?,
) {
    val done: Int get() = existing + generated
    val remaining: Int get() = total - done - failed

    // Rounded down, so it only says 100 once everything is done
    val percent: Double get() = if (total == 0) FULL else done * PERMILLE / total / TENTHS

    val timeLeft: Duration?
        get() = perSecond?.takeIf { it > 0 }?.let { (remaining / it * NANOS_PER_SECOND).nanoseconds }

    private companion object {
        const val FULL = 100.0
        const val PERMILLE = 1000L
        const val TENTHS = 10.0
        const val NANOS_PER_SECOND = 1e9
    }
}

/**
 * Which columns are left to request, and the count of the rest. Safe to use from any thread.
 *
 * @param area every column to have in the end
 * @param saved the columns already saved in the world
 */
class PregenerationQueue(area: LongArray, saved: Set<Long>, private val nanoTime: () -> Long = System::nanoTime) {

    private class Sample(val at: Long, val generated: Int)

    private val total = area.size
    private val waiting = area.filterTo(ArrayDeque()) { it !in saved }
    private val existing = total - waiting.size
    private var generated = 0
    private var failed = 0
    private val samples = ArrayDeque<Sample>()

    /**
     * Takes the next column to request, or null when all have been.
     */
    @Synchronized
    fun next(): Long? = waiting.removeFirstOrNull()

    @Synchronized
    fun isEmpty(): Boolean = waiting.isEmpty()

    @Synchronized
    fun generated() {
        generated++
    }

    @Synchronized
    fun failed() {
        failed++
    }

    /**
     * Counts [columns] as failed that were thought to be generated.
     */
    @Synchronized
    fun lost(columns: Int) {
        val moved = columns.coerceAtMost(generated)
        generated -= moved
        failed += moved
    }

    /**
     * Notes the count for the speed. Called regularly while generating.
     */
    @Synchronized
    fun sample() {
        val now = nanoTime()
        samples += Sample(now, generated)
        while (now - samples.first().at > SPEED_WINDOW_NANOS) samples.removeFirst()
    }

    /**
     * Starts the speed afresh, so time spent paused doesn't count.
     */
    @Synchronized
    fun resetSpeed() = samples.clear()

    @Synchronized
    fun progress(): PregenerationProgress =
        PregenerationProgress(total, existing, generated, failed, perSecond())

    private fun perSecond(): Double? {
        val first = samples.firstOrNull() ?: return null
        val last = samples.last()
        val seconds = (last.at - first.at).nanoseconds.toDouble(DurationUnit.SECONDS)
        return if (seconds < MIN_SPEED_SECONDS) null else (last.generated - first.generated) / seconds
    }

    private companion object {
        const val SPEED_WINDOW_NANOS = 60_000_000_000L
        const val MIN_SPEED_SECONDS = 5.0
    }
}
