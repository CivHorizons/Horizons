package net.civhorizons.horizons.database.section

import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Loads the saved contents of newly loaded chunk sections from the database.
 *
 * Requests made within a few milliseconds of each other, as when a whole column loads, are batched into one [query]
 * per world, run on [executor]. Changes not yet saved are laid over the result, which is handed to [fill] on the world
 * thread. Failed loads are retried with backoff until they succeed. Loads for a world that has stopped are dropped.
 *
 * @param C a change waiting to be saved
 * @param E what a section holds at one position
 */
abstract class SectionLoader<C : Any, E : Any>(
    private val name: String,
    private val writes: DatabaseWriter.Channel<BlockKey, C>,
    private val executor: ExecutorService,
    private val logger: HytaleLogger,
    metrics: SectionLoadMetrics,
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
     * The database rows of [sections], by section. Sections with none may be left out. Runs off the world thread.
     */
    protected abstract fun query(world: UUID, sections: List<SectionPos>): Map<SectionPos, Map<BlockPos, E>>

    /**
     * What is at a position once [change] is saved: a copy the section may change, or null if nothing.
     */
    protected abstract fun valueAfter(change: C): E?

    /**
     * Put [entries] into the loaded section at [ref], unless it was already filled. Runs on the world thread.
     */
    protected abstract fun fill(ref: Ref<ChunkStore>, entries: Map<BlockPos, E>)

    /**
     * Load the main grid section at [section] in [world]. Safe to call from any thread.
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
            read(world.worldConfig.uuid, requests.keys.toList())
        } catch (e: Exception) {
            retry(world, requests, attempt, e)
            return
        }
        handOver(world, requests, loaded)
        metrics.received(requests.size)
    }

    /**
     * What each of [sections] holds: the database rows, overridden by changes not yet saved.
     */
    internal fun read(world: UUID, sections: List<SectionPos>): Map<SectionPos, Map<BlockPos, E>> {
        // Taken before the query: a change missing from it was committed before the query ran, so the query sees it.
        // A section refuses or keeps changes made while it loads, so nothing newer is missed either.
        val pending = writes.snapshot().entries.filter { it.key.world == world }.groupBy { it.key.section }
        val rows = query(world, sections)
        return sections.associateWith { section ->
            HashMap(rows[section].orEmpty()).apply {
                pending[section].orEmpty().forEach { (key, change) ->
                    val value = valueAfter(change)
                    if (value == null) remove(key.pos) else put(key.pos, value)
                }
            }
        }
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
    private fun handOver(world: World, requests: Map<SectionPos, Long>, loaded: Map<SectionPos, Map<BlockPos, E>>) {
        try {
            world.execute {
                val grid = world.chunkStore
                loaded.forEach { (pos, entries) ->
                    // The section may have unloaded meanwhile. Its next load asks again.
                    grid.getChunkSectionReference(pos.x, pos.y, pos.z)?.takeIf { it.isValid }?.let { fill(it, entries) }
                }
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
