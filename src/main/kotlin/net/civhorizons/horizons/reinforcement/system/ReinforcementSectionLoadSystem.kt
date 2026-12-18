package net.civhorizons.horizons.reinforcement.system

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
import net.civhorizons.horizons.reinforcement.ReinforcementLoader
import net.civhorizons.horizons.reinforcement.SectionPos
import net.civhorizons.horizons.reinforcement.component.BlockReinforcementSection

/**
 * Asks the [ReinforcementLoader] for the reinforcements of each main grid section as it loads.
 *
 * Reinforcements only exist on the main grid, so sections of other grids are ready, and empty, straight away.
 * Nothing happens on unload: the database writer keeps its own copies of unsaved changes.
 */
class ReinforcementSectionLoadSystem(
    private val sectionType: ComponentType<ChunkStore, BlockReinforcementSection>,
    private val loader: ReinforcementLoader,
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
        val reinforcements = store.getComponent(ref, sectionType) ?: return
        val chunkSection = store.getComponent(ref, ChunkSection.getComponentType()) ?: return
        val grid = ChunkGrid.getParentChunkGrid(store, ref)
        if (grid == null || !grid.isMainChunkGrid) {
            reinforcements.fill(emptyMap())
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
