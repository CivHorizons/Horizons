package net.civhorizons.horizons.world.pregeneration

import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.world.WorldConfig
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * When pregeneration has to hold back for the server's sake.
 */
class PregenerationLimits(private val config: () -> WorldConfig) {

    private val memoryWait = MemoryWait()

    /**
     * What [world] needs to recover from before more is generated, or null to go ahead.
     */
    fun reasonToWait(world: World): PregenerationRun.Waiting? {
        val runtime = Runtime.getRuntime()
        val used = runtime.totalMemory() - runtime.freeMemory()
        val wait = memoryWait.check(used > runtime.maxMemory() * MAX_HEAP_USE, System.nanoTime())
        return when {
            world.bufferedTickLengthMetricSet.getAverage(TICK_TEN_SECONDS) > world.tickStepNanos ->
                PregenerationRun.Waiting.SLOW_TICKS
            wait -> PregenerationRun.Waiting.MEMORY
            else -> null
        }
    }

    /**
     * What an admin has to look at before [run] can go on, or null if nothing.
     */
    fun reasonToStop(run: PregenerationRun): String? {
        val freeGb = Files.getFileStore(run.world.savePath).usableSpace / BYTES_PER_GB
        return when {
            freeGb < config().pregenerationMinFreeDiskGb -> "only $freeGb GB of disk space is left"
            run.failuresInARow >= MAX_FAILURES_IN_A_ROW -> "${run.failuresInARow} chunks in a row failed"
            else -> null
        }
    }

    private companion object {
        const val BYTES_PER_GB = 1L shl 30

        // World ticks are averaged over 10 seconds, 1 minute and 5 minutes
        const val TICK_TEN_SECONDS = 0

        // Hytale unloads chunks faster from 85%
        const val MAX_HEAP_USE = 0.8
        const val MAX_FAILURES_IN_A_ROW = 50
    }
}

/**
 * Gives Hytale time to unload chunks when memory is short, but never waits for good.
 *
 * Memory in use includes what is no longer needed, which Java only clears out as more is asked for. With nothing being
 * generated that may not happen, so every so often some has to be.
 */
class MemoryWait {

    private var since: Long? = null

    /**
     * Whether to wait. Called regularly, with whether memory is [short] at the time [now], in nanoseconds.
     */
    fun check(short: Boolean, now: Long): Boolean {
        val start = since ?: now
        val wait = short && now - start < MAX_WAIT_NANOS
        since = if (wait) start else null
        return wait
    }

    private companion object {
        // Longer than Hytale takes to unload chunks nobody is near
        val MAX_WAIT_NANOS = TimeUnit.SECONDS.toNanos(15)
    }
}
