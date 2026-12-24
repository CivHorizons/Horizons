package net.civhorizons.horizons.database

import com.hypixel.hytale.component.AddReason
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Component
import com.hypixel.hytale.component.ComponentType
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.component.RemoveReason
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.RefSystem
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore

/**
 * Asks for the saved contents of each main grid section as it loads.
 *
 * Only the main grid has any, so sections of other grids are ready, and empty, straight away.
 * Nothing happens on unload: the database writer keeps its own copies of unsaved changes.
 *
 * Hytale registers each system class only once, so every kind of section needs its own subclass.
 *
 * @param request loads the section at a position, and fills it later
 * @param fillEmpty marks a section ready, with nothing in it
 */
abstract class SectionLoadSystem<T : Component<ChunkStore>>(
    private val sectionType: ComponentType<ChunkStore, T>,
    private val request: (World, SectionPos) -> Unit,
    private val fillEmpty: (T) -> Unit,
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
            fillEmpty(section)
            return
        }
        request(grid.world, SectionPos(chunkSection.x, chunkSection.y, chunkSection.z))
    }

    override fun onEntityRemove(
        ref: Ref<ChunkStore>,
        reason: RemoveReason,
        store: Store<ChunkStore>,
        commandBuffer: CommandBuffer<ChunkStore>,
    ) = Unit
}
