package net.civhorizons.horizons.reinforcement

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.ResourceType
import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.DatabaseWriter
import net.civhorizons.horizons.database.SectionLoader
import net.civhorizons.horizons.database.SectionPos
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.reinforcement.component.BlockPos
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.CrackedSections
import java.util.concurrent.ExecutorService

/**
 * Fills newly loaded chunk sections with their reinforcements from the database, through a [SectionLoader].
 *
 * A section stays [BlockReinforcementSection.State.LOADING], and so protected, until its reinforcements arrive.
 */
class ReinforcementLoader(
    private val repository: ReinforcementRepository,
    private val writes: DatabaseWriter.Channel<ReinforcementKey, ReinforcementChange>,
    executor: ExecutorService,
    private val sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
    private val crackedType: ResourceType<ChunkStore, CrackedSections>,
    logger: HytaleLogger,
    metrics: SectionLoadMetrics,
) : AutoCloseable {

    private val loader = SectionLoader("Reinforcement", executor, logger, metrics, ::load, ::apply)

    /**
     * Load the reinforcements of the main grid section at [section] in [world]. Safe to call from any thread.
     */
    fun request(world: World, section: SectionPos) = loader.request(world, section)

    private fun load(world: World, sections: List<SectionPos>): Map<SectionPos, Map<BlockPos, BlockReinforcement>> {
        val worldId = world.worldConfig.uuid
        // Taken before the query: a change missing from it was committed before the query ran, so the query
        // sees it. Sections can't change while loading, so nothing newer can arrive for them meanwhile.
        val wanted = sections.toSet()
        val pending = writes.snapshot().filterKeys { it.world == worldId && it.section in wanted }
        val rows = repository.loadSections(worldId, sections)
        return sections.associateWith { section ->
            val changes = pending.filterKeys { it.section == section }.mapKeys { it.key.pos }
            merge(rows[section].orEmpty(), changes)
        }
    }

    private fun apply(world: World, loaded: Map<SectionPos, Map<BlockPos, BlockReinforcement>>) {
        val grid = world.chunkStore
        loaded.forEach { (pos, entries) ->
            // The section may have unloaded meanwhile. Its next load asks again.
            val ref = grid.getChunkSectionReference(pos.x, pos.y, pos.z)?.takeIf { it.isValid } ?: return@forEach
            val section = grid.store.getComponent(ref, sectionType) ?: return@forEach
            // Already filled by an earlier request, and possibly changed since
            if (section.isLoading) {
                section.fill(entries)
                grid.store.getResource(crackedType).track(ref, section)
            }
        }
    }

    override fun close() = loader.close()

    companion object {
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
