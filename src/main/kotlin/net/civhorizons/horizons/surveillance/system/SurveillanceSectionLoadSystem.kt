package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.AddReason
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.RemoveReason
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.RefSystem
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore
import net.civhorizons.horizons.database.SectionPos
import net.civhorizons.horizons.surveillance.SurveillanceLoader
import net.civhorizons.horizons.surveillance.component.SurveillanceSection

/**
 * Asks the [SurveillanceLoader] for the Sentries and Sentinels of each main grid section as it loads.
 *
 * They only exist on the main grid, since they need a reinforcement, so sections of other grids are ready, and empty,
 * straight away.
 */
class SurveillanceSectionLoadSystem(
    private val sectionType: ComponentType<ChunkStore, SurveillanceSection>,
    private val loader: SurveillanceLoader,
) : RefSystem<ChunkStore>() {

    private val query: Query<ChunkStore> = Query.and(ChunkSection.getComponentType(), sectionType)

    override fun getQuery(): Query<ChunkStore> = query

    @Suppress("ReturnCount")
    override fun onEntityAdded(
        ref: Ref<ChunkStore>,
        reason: AddReason,
        store: Store<ChunkStore>,
        commandBuffer: CommandBuffer<ChunkStore>,
    ) {
        val section = store.getComponent(ref, sectionType) ?: return
        val chunkSection = store.getComponent(ref, ChunkSection.getComponentType()) ?: return
        val grid = ChunkGrid.getParentChunkGrid(store, ref)
        if (grid == null || !grid.isMainChunkGrid) {
            section.fill(emptyMap())
            return
        }
        loader.request(grid.world, SectionPos(chunkSection.x, chunkSection.y, chunkSection.z))
    }

    override fun onEntityRemove(
        ref: Ref<ChunkStore>,
        reason: RemoveReason,
        store: Store<ChunkStore>,
        commandBuffer: CommandBuffer<ChunkStore>,
    ) = Unit
}
