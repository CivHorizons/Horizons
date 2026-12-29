package net.civhorizons.horizons.reinforcement.data

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.ResourceType
import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.database.section.SectionLoader
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection
import net.civhorizons.horizons.reinforcement.component.CrackedSections
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import java.util.UUID
import java.util.concurrent.ExecutorService

/**
 * Fills newly loaded chunk sections with their reinforcements from the database.
 *
 * A section stays [BlockReinforcementSection.State.LOADING], and so protected, until its reinforcements arrive.
 */
class ReinforcementLoader(
    private val repository: ReinforcementRepository,
    writes: DatabaseWriter.Channel<BlockKey, ReinforcementChange>,
    executor: ExecutorService,
    private val sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
    private val crackedType: ResourceType<ChunkStore, CrackedSections>,
    logger: HytaleLogger,
    metrics: SectionLoadMetrics,
) : SectionLoader<ReinforcementChange, BlockReinforcement>("Reinforcement", writes, executor, logger, metrics) {

    override fun query(world: UUID, sections: List<SectionPos>): Map<SectionPos, Map<BlockPos, BlockReinforcement>> =
        repository.loadSections(world, sections)

    override fun valueAfter(change: ReinforcementChange): BlockReinforcement? =
        (change as? ReinforcementChange.Upsert)?.reinforcement?.copy()

    override fun fill(ref: Ref<ChunkStore>, entries: Map<BlockPos, BlockReinforcement>) {
        val section = ref.store.getComponent(ref, sectionType) ?: return
        // Already filled by an earlier request, and possibly changed since
        if (section.isLoading) {
            section.fill(entries)
            ref.store.getResource(crackedType).track(ref, section)
        }
    }
}
