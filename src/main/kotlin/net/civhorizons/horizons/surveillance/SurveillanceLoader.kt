package net.civhorizons.horizons.surveillance

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.database.SectionLoader
import net.civhorizons.horizons.database.SectionPos
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.reinforcement.component.BlockPos
import net.civhorizons.horizons.surveillance.component.SurveillanceSection
import java.util.concurrent.ExecutorService

/**
 * Fills newly loaded chunk sections with their Sentries and Sentinels from the database, through a [SectionLoader].
 */
class SurveillanceLoader(
    private val repository: SurveillanceRepository,
    private val writes: DatabaseWriter.Channel<SurveillanceKey, SurveillanceChange>,
    executor: ExecutorService,
    private val sectionType: ComponentType<ChunkStore, SurveillanceSection>,
    logger: HytaleLogger,
    metrics: SectionLoadMetrics,
) : AutoCloseable {

    private val loader = SectionLoader("Surveillance", executor, logger, metrics, ::load, ::apply)

    /**
     * Load the blocks of the main grid section at [section] in [world]. Safe to call from any thread.
     */
    fun request(world: World, section: SectionPos) = loader.request(world, section)

    private fun load(world: World, sections: List<SectionPos>): Map<SectionPos, Map<BlockPos, SurveillanceBlock>> {
        val worldId = world.worldConfig.uuid
        // Taken before the query, so a change missing from it was committed before the query ran
        val wanted = sections.toSet()
        val pending = writes.snapshot().filterKeys { it.world == worldId && it.section in wanted }
        val rows = repository.loadSections(worldId, sections)
        return sections.associateWith { section ->
            val changes = pending.filterKeys { it.section == section }.mapKeys { it.key.pos }
            merge(rows[section].orEmpty(), changes)
        }
    }

    private fun apply(world: World, loaded: Map<SectionPos, Map<BlockPos, SurveillanceBlock>>) {
        val grid = world.chunkStore
        loaded.forEach { (pos, entries) ->
            // The section may have unloaded meanwhile. Its next load asks again.
            val ref = grid.getChunkSectionReference(pos.x, pos.y, pos.z)?.takeIf { it.isValid } ?: return@forEach
            val section = grid.store.getComponent(ref, sectionType) ?: return@forEach
            if (section.isLoading) section.fill(entries)
        }
    }

    override fun close() = loader.close()

    companion object {
        /**
         * What a section holds: the database rows, overridden by changes not yet saved.
         */
        fun merge(
            rows: Map<BlockPos, SurveillanceBlock>,
            pending: Map<BlockPos, SurveillanceChange>,
        ): Map<BlockPos, SurveillanceBlock> = HashMap(rows).apply {
            pending.forEach { (pos, change) ->
                when (change) {
                    is SurveillanceChange.Upsert -> put(pos, change.block.copy())
                    SurveillanceChange.Delete -> remove(pos)
                }
            }
        }
    }
}
