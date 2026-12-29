package net.civhorizons.horizons.surveillance.data

import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.logger.HytaleLogger
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.metrics.SectionLoadMetrics
import net.civhorizons.horizons.database.section.SectionLoader
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.surveillance.component.SurveillanceSection
import net.civhorizons.horizons.surveillance.model.SurveillanceBlock
import net.civhorizons.horizons.surveillance.model.SurveillanceChange
import net.civhorizons.horizons.util.BlockKey
import net.civhorizons.horizons.util.BlockPos
import net.civhorizons.horizons.util.SectionPos
import java.util.UUID
import java.util.concurrent.ExecutorService

/**
 * Fills newly loaded chunk sections with their Sentries and Sentinels from the database.
 */
class SurveillanceLoader(
    private val repository: SurveillanceRepository,
    writes: DatabaseWriter.Channel<BlockKey, SurveillanceChange>,
    executor: ExecutorService,
    private val sectionType: ComponentType<ChunkStore, SurveillanceSection>,
    logger: HytaleLogger,
    metrics: SectionLoadMetrics,
) : SectionLoader<SurveillanceChange, SurveillanceBlock>("Surveillance", writes, executor, logger, metrics) {

    override fun query(world: UUID, sections: List<SectionPos>): Map<SectionPos, Map<BlockPos, SurveillanceBlock>> =
        repository.loadSections(world, sections)

    override fun valueAfter(change: SurveillanceChange): SurveillanceBlock? =
        (change as? SurveillanceChange.Upsert)?.block?.copy()

    override fun fill(ref: Ref<ChunkStore>, entries: Map<BlockPos, SurveillanceBlock>) {
        val section = ref.store.getComponent(ref, sectionType) ?: return
        // Already filled by an earlier request, and possibly changed since
        if (section.isLoading) section.fill(entries)
    }
}
