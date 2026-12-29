package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent
import com.hypixel.hytale.server.core.modules.block.BlockModule
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogDetail

/**
 * Sentinels log the containers players open near them: chests, barrels, and anything else holding items.
 */
class SurveillanceContainerSystem(
    private val service: SurveillanceService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<UseBlockEvent.Post>(UseBlockEvent.Post::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: UseBlockEvent.Post,
    ) {
        if (!event.chunkGrid.isMainChunkGrid) return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val location = service.reinforcements.locate(event.chunkGrid, event.targetBlock) ?: return
        val origin = location.origin
        val grid = location.grid
        val blockEntity = BlockModule.getBlockEntity(grid.store, location.sectionRef, origin.x, origin.y, origin.z)
            ?.takeIf { it.isValid } ?: return
        grid.store.getComponent(blockEntity, ItemContainerBlock.getComponentType()) ?: return

        val detail = LogDetail.ofBlock(location.blockType?.id)
        service.recordAround(grid.world, LogAction.OPEN_CONTAINER, playerRef, origin.x, origin.y, origin.z, detail)
    }
}
