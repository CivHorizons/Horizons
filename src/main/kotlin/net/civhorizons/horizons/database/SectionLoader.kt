package net.civhorizons.horizons.database

import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.math.util.ChunkUtil
import com.hypixel.hytale.server.core.universe.world.World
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
 * backoff until they succeed.
 *
 * @param load reads the given sections of a world, with any changes not yet saved laid over them. Runs off the world
 * thread.
 * @param apply puts loaded data into the sections still loaded. Runs on the world thread.
 */
class SectionLoader<E>(
    private val name: String,
    private val executor: ExecutorService,
    private val logger: HytaleLogger,
    private val load: (world: World, sections: List<SectionPos>) -> Map<SectionPos, E>,
    private val apply: (world: World, loaded: Map<SectionPos, E>) -> Unit,
) : AutoCloseable {

    private val queued = ConcurrentHashMap<World, MutableSet<SectionPos>>()
    private val drainScheduled = AtomicBoolean(false)
    private val scheduler = Executors.newSingleThreadScheduledExecutor {
        Thread(it, "Horizons-${name}Loader").apply { isDaemon = true }
    }

    /**
     * Load [section] of [world]. Safe to call from any thread.
     */
    fun request(world: World, section: SectionPos) {
        queued.computeIfAbsent(world) { ConcurrentHashMap.newKeySet() }.add(section)
        if (drainScheduled.compareAndSet(false, true)) {
            scheduler.schedule(::drain, BATCH_WINDOW_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun drain() {
        drainScheduled.set(false)
        queued.forEach { (world, set) ->
            val sections = set.toList()
            set.removeAll(sections.toSet())
            sections.chunked(MAX_SECTIONS_PER_QUERY).forEach { batch -> executor.execute { run(world, batch, 0) } }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun run(world: World, sections: List<SectionPos>, attempt: Int) {
        try {
            val loaded = load(world, sections)
            world.execute { apply(world, loaded) }
        } catch (e: Exception) {
            val delay = min(MAX_RETRY_MS, RETRY_BASE_MS shl min(attempt, MAX_RETRY_SHIFT))
            logger.atSevere().withCause(e)
                .log("Loading $name for ${sections.size} sections failed, retrying in ${delay}ms")
            if (!scheduler.isShutdown) {
                val retry = Runnable { executor.execute { run(world, sections, attempt + 1) } }
                scheduler.schedule(retry, delay, TimeUnit.MILLISECONDS)
            }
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
