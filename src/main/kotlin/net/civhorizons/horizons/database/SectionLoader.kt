package net.civhorizons.horizons.database

import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * A chunk section's coordinates: world block coordinates shifted right by [ChunkUtil.BITS].
 */
data class SectionPos(val x: Int, val y: Int, val z: Int) {
    companion object {
        fun of(x: Int, y: Int, z: Int) = SectionPos(x shr ChunkUtil.BITS, y shr ChunkUtil.BITS, z shr ChunkUtil.BITS)
    }
}

/**
 * Loads data for newly loaded chunk sections from the database.
 *
 * Requests made within a few milliseconds of each other, as when a whole column loads, are batched into one [load]
 * per world, run on [executor]. The result is handed to [apply] on the world thread. Failed loads are retried with
 * backoff until they succeed. Loads for a world that has stopped are dropped.
 *
 * @param load reads the given sections of a world, with any changes not yet saved laid over them. Runs off the world
 * thread.
 * @param apply puts loaded data into the sections still loaded. Runs on the world thread.
 */
class SectionLoader<E>(
    private val name: String,
    private val executor: ExecutorService,
    private val logger: HytaleLogger,
    metrics: SectionLoadMetrics,
    private val load: (world: World, sections: List<SectionPos>) -> Map<SectionPos, E>,
    private val apply: (world: World, loaded: Map<SectionPos, E>) -> Unit,
) : AutoCloseable {

    private val metrics = metrics.of(name)

    private data class Request(val world: World, val section: SectionPos)

    // The sections to load, and when they were asked for. Holds no world once its sections are taken, or removed worlds
    // could never be freed.
    private val queued = ConcurrentHashMap<Request, Long>()
    private val drainScheduled = AtomicBoolean(false)
    private val scheduler = Executors.newSingleThreadScheduledExecutor {
        Thread(it, "Horizons-${name}Loader").apply { isDaemon = true }
    }

    /**
     * Load [section] of [world]. Safe to call from any thread.
     */
    fun request(world: World, section: SectionPos) {
        if (queued.putIfAbsent(Request(world, section), System.nanoTime()) == null) metrics.requested()
        if (drainScheduled.compareAndSet(false, true)) {
            scheduler.schedule(::drain, BATCH_WINDOW_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun drain() {
        drainScheduled.set(false)
        val taken = queued.toList()
        taken.forEach { (request, _) -> queued.remove(request) }
        taken.groupBy({ (request, _) -> request.world }, { (request, askedAt) -> request.section to askedAt })
            .forEach { (world, sections) ->
                sections.chunked(MAX_SECTIONS_PER_QUERY).forEach { batch ->
                    executor.execute { run(world, batch.toMap(), 0) }
                }
            }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun run(world: World, requests: Map<SectionPos, Long>, attempt: Int) {
        val loaded = try {
            load(world, requests.keys.toList())
        } catch (e: Exception) {
            retry(world, requests, attempt, e)
            return
        }
        handOver(world, requests, loaded)
        metrics.received(requests.size)
    }

    private fun retry(world: World, requests: Map<SectionPos, Long>, attempt: Int, cause: Exception) {
        val delay = min(MAX_RETRY_MS, RETRY_BASE_MS shl min(attempt, MAX_RETRY_SHIFT))
        logger.atSevere().withCause(cause)
            .log("Loading $name for ${requests.size} sections failed, retrying in ${delay}ms")
        if (scheduler.isShutdown) return
        metrics.retried(requests.size)
        val retry = Runnable { executor.execute { run(world, requests, attempt + 1) } }
        scheduler.schedule(retry, delay, TimeUnit.MILLISECONDS)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun handOver(world: World, requests: Map<SectionPos, Long>, loaded: Map<SectionPos, E>) {
        try {
            world.execute {
                apply(world, loaded)
                val now = System.nanoTime()
                requests.values.forEach { metrics.applied(it, now) }
            }
        } catch (_: RuntimeException) {
            // The world has stopped for good, and its sections with it
            logger.atFine().log("Dropped $name for ${requests.size} sections of ${world.name}, which has stopped")
        }
    }

    override fun close() {
        scheduler.shutdownNow()
    }

    private companion object {
        const val BATCH_WINDOW_MS = 5L
        const val MAX_SECTIONS_PER_QUERY = 256
        const val RETRY_BASE_MS = 250L
        const val MAX_RETRY_MS = 10_000L
        const val MAX_RETRY_SHIFT = 6
    }
}
