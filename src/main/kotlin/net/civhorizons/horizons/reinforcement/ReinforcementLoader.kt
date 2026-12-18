package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.reinforcement.component.BlockPos
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Fills newly loaded chunk sections with their reinforcements from the database.
 *
 * Requests made within a few milliseconds of each other, as when a whole column loads, are batched into one query
 * per world. The result is applied on the world thread. A section stays [BlockReinforcementSection.State.LOADING],
 * and so protected, until then, and failed queries are retried until they succeed.
 */
class ReinforcementLoader(
    private val repository: ReinforcementRepository,
    private val writes: DatabaseWriter.Channel<ReinforcementKey, ReinforcementChange>,
    private val executor: ExecutorService,
    private val sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
    private val logger: HytaleLogger,
) : AutoCloseable {

    private val queued = ConcurrentHashMap<World, MutableSet<SectionPos>>()
    private val drainScheduled = AtomicBoolean(false)
    private val scheduler = Executors.newSingleThreadScheduledExecutor {
        Thread(it, "Horizons-ReinforcementLoader").apply { isDaemon = true }
    }

    /**
     * Load the reinforcements of the main grid section at [section] in [world]. Safe to call from any thread.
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
            sections.chunked(MAX_SECTIONS_PER_QUERY).forEach { batch -> executor.execute { load(world, batch, 0) } }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun load(world: World, sections: List<SectionPos>, attempt: Int) {
        try {
            val worldId = world.worldConfig.uuid
            // Taken before the query: a change missing from it was committed before the query ran, so the query
            // sees it. Sections can't change while loading, so nothing newer can arrive for them meanwhile.
            val wanted = sections.toSet()
            val pending = writes.snapshot().filterKeys { it.world == worldId && it.section in wanted }
            val rows = repository.loadSections(worldId, sections)
            val loaded = sections.associateWith { section ->
                val changes = pending.filterKeys { it.section == section }.mapKeys { it.key.pos }
                merge(rows[section].orEmpty(), changes)
            }
            world.execute { apply(world, loaded) }
        } catch (e: Exception) {
            val delay = min(MAX_RETRY_MS, RETRY_BASE_MS shl min(attempt, MAX_RETRY_SHIFT))
            logger.atSevere().withCause(e)
                .log("Loading reinforcements for ${sections.size} sections failed, retrying in ${delay}ms")
            if (!scheduler.isShutdown) {
                val retry = Runnable { executor.execute { load(world, sections, attempt + 1) } }
                scheduler.schedule(retry, delay, TimeUnit.MILLISECONDS)
            }
        }
    }

    private fun apply(world: World, loaded: Map<SectionPos, Map<BlockPos, BlockReinforcement>>) {
        val grid = world.chunkStore
        loaded.forEach { (pos, entries) ->
            // The section may have unloaded meanwhile. Its next load asks again.
            val ref = grid.getChunkSectionReference(pos.x, pos.y, pos.z)?.takeIf { it.isValid } ?: return@forEach
            val section = grid.store.getComponent(ref, sectionType) ?: return@forEach
            // Already filled by an earlier request, and possibly changed since
            if (section.isLoading) section.fill(entries)
        }
    }

    override fun close() {
        scheduler.shutdownNow()
    }

    companion object {
        private const val BATCH_WINDOW_MS = 5L
        private const val MAX_SECTIONS_PER_QUERY = 256
        private const val RETRY_BASE_MS = 250L
        private const val MAX_RETRY_MS = 10_000L
        private const val MAX_RETRY_SHIFT = 6

        /**
         * What a section holds: the database rows, overridden by changes not yet saved.
         */
        fun merge(
            rows: Map<BlockPos, BlockReinforcement>,
            pending: Map<BlockPos, ReinforcementChange>,
        ): Map<BlockPos, BlockReinforcement> = HashMap(rows).apply {
            pending.forEach { (pos, change) ->
                when (change) {
                    is ReinforcementChange.Upsert -> put(pos, change.reinforcement.copy())
                    ReinforcementChange.Delete -> remove(pos)
                }
            }
        }
    }
}
