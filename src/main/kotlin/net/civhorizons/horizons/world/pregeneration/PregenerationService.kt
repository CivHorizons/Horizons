package net.civhorizons.horizons.world.pregeneration

import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.world.WorldConfig
import net.civhorizons.horizons.world.WorldModule
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Generates a circle of the world ahead of time. One runs at a time.
 *
 * A run is remembered in the world's folder until it finishes or is cancelled, and [resumeSaved] carries on with it.
 * The columns already saved in the world are left as they are.
 */
@Suppress("TooManyFunctions")
class PregenerationService(private val config: () -> WorldConfig) {

    enum class StartResult { STARTED, ALREADY_STARTED, NOT_SAVING }

    @Volatile
    var run: PregenerationRun? = null
        private set

    // How the last run ended, until another starts
    @Volatile
    var finished: PregenerationProgress? = null
        private set

    private val limits = PregenerationLimits(config)
    private var nextCheck = 0L
    private var nextLog = 0L

    @Synchronized
    fun start(world: World, radius: Int): StartResult {
        val saves = world.worldConfig.canSaveChunks() && world.worldConfig.shouldSaveNewChunks()
        return when {
            run != null -> StartResult.ALREADY_STARTED
            !saves -> StartResult.NOT_SAVING
            else -> {
                begin(PregenerationRun(world, radius, paused = false))
                StartResult.STARTED
            }
        }
    }

    /**
     * Carries on with the run saved in [world]'s folder, if there is one.
     */
    @Synchronized
    fun resumeSaved(world: World) {
        val state = PregenerationStateFile(world.savePath).read() ?: return
        if (run != null) return
        val next = if (state.paused) "is paused, carry on with /pregenerate resume" else "carries on from before"
        WorldModule.LOGGER.atInfo().log("Pregeneration $next")
        begin(PregenerationRun(world, state.radius, state.paused))
    }

    /**
     * Pauses the run, also across restarts. False if there is nothing to pause.
     */
    @Synchronized
    fun pause(): Boolean {
        val run = run?.takeIf { !it.paused } ?: return false
        run.paused = true
        run.waiting = null
        save(run)
        WorldModule.LOGGER.atInfo().log("Pregeneration paused")
        return true
    }

    @Synchronized
    fun resume(): Boolean {
        val run = run?.takeIf { it.paused } ?: return false
        run.queue?.resetSpeed()
        run.paused = false
        save(run)
        WorldModule.LOGGER.atInfo().log("Pregeneration resumed")
        return true
    }

    /**
     * Ends the run, keeping what it generated.
     */
    @Synchronized
    fun cancel(): Boolean {
        val run = run ?: return false
        end(run)
        WorldModule.LOGGER.atInfo().log("Pregeneration cancelled")
        return true
    }

    /**
     * Moves the run along. Called on the thread of the world that owns [store], every tick.
     */
    @Synchronized
    fun tick(store: Store<ChunkStore>) {
        val run = run?.takeIf { it.world === store.externalData.world && !it.checking } ?: return
        val queue = run.queue ?: return

        // Paused or not, as columns already requested still arrive
        run.settle(queue, store)
        if (run.isFinished(queue)) check(run, queue) else if (!run.paused) advance(run, queue)
    }

    private fun advance(run: PregenerationRun, queue: PregenerationQueue) {
        val now = System.nanoTime()
        if (now - nextCheck >= 0) {
            nextCheck = now + CHECK_NANOS
            queue.sample()
            run.waiting = limits.reasonToWait(run.world)
            limits.reasonToStop(run)?.let { stop(run, it) }
        }
        if (now - nextLog >= 0) {
            nextLog = now + LOG_NANOS
            WorldModule.LOGGER.atInfo().log("Pregeneration: ${describe(queue.progress())}")
        }
        if (!run.paused && run.waiting == null) {
            run.request(queue, config().pregenerationMaxInFlight.coerceAtLeast(1))
        }
    }

    // Pauses rather than waits, as nothing here gets better by itself
    private fun stop(run: PregenerationRun, reason: String) {
        WorldModule.LOGGER.atSevere().log("Pausing pregeneration, $reason")
        run.resetFailuresInARow()
        pause()
    }

    private fun begin(run: PregenerationRun) {
        finished = null
        nextCheck = System.nanoTime()
        nextLog = nextCheck + LOG_NANOS
        save(run)
        this.run = run

        // Reads the whole list of saved columns, too slow for the world thread
        inBackground(run, "Pregeneration could not start") {
            val queue = PregenerationQueue(PregenerationArea(run.radius).columns(), savedColumns(run.world))
            val progress = queue.progress()
            WorldModule.LOGGER.atInfo().log(
                "Pregenerating ${progress.total} chunks within ${run.radius} blocks of 0,0, " +
                    "${progress.existing} of them already saved",
            )
            run.queue = queue
        }
    }

    /**
     * Looks every column up in the world before calling the run finished.
     */
    private fun check(run: PregenerationRun, queue: PregenerationQueue) {
        run.checking = true
        inBackground(run, "Pregeneration could not be checked") {
            val saved = savedColumns(run.world)
            val missing = PregenerationArea(run.radius).columns().count { it !in saved }
            finish(run, queue, missing)
        }
    }

    @Synchronized
    private fun finish(run: PregenerationRun, queue: PregenerationQueue, missing: Int) {
        // Cancelled meanwhile
        if (this.run !== run) return
        queue.lost((missing - queue.progress().failed).coerceAtLeast(0))
        val progress = queue.progress()
        end(run)
        finished = progress
        if (progress.failed == 0) {
            WorldModule.LOGGER.atInfo().log("Pregeneration finished: ${describe(progress)}")
        } else {
            WorldModule.LOGGER.atWarning().log(
                "Pregeneration ended with ${progress.failed} chunks missing, start it again to retry them",
            )
        }
    }

    private fun savedColumns(world: World): Set<Long> {
        val loader = checkNotNull(world.chunkStore.loader) { "${world.name} has no chunk storage" }
        return loader.indexes.toHashSet()
    }

    /**
     * A failure leaves the run saved, so the next restart tries it again.
     */
    private fun inBackground(run: PregenerationRun, failure: String, work: () -> Unit) {
        CompletableFuture.runAsync(work).exceptionally { cause ->
            WorldModule.LOGGER.atSevere().withCause(cause).log(failure)
            synchronized(this) { if (this.run === run) this.run = null }
            null
        }
    }

    private fun save(run: PregenerationRun) =
        PregenerationStateFile(run.world.savePath).write(PregenerationState(run.radius, run.paused))

    private fun end(run: PregenerationRun) {
        this.run = null
        PregenerationStateFile(run.world.savePath).delete()
    }

    private fun describe(progress: PregenerationProgress): String {
        val speed = progress.perSecond?.let { ", ${"%.1f".format(it)} a second" }.orEmpty()
        val left = progress.timeLeft?.let { ", ${it.inWholeMinutes} minutes left" }.orEmpty()
        val done = "${progress.done} of ${progress.total} chunks (${progress.percent}%)"
        return "$done, ${progress.failed} failed$speed$left"
    }

    private companion object {
        val CHECK_NANOS = TimeUnit.SECONDS.toNanos(1)
        val LOG_NANOS = TimeUnit.MINUTES.toNanos(1)
    }
}
