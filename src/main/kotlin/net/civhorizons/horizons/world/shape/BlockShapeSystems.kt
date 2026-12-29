package net.civhorizons.horizons.world.shape

import com.hypixel.hytale.component.Archetype
import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem

/**
 * Once a block is placed, any shaped block it touches, or that it is, takes the shape for its neighbours. The shaper
 * looks at the world a tick later, so a placement something cancels after this changes nothing.
 */
class ShapePlaceSystem(
    private val shaper: BlockShaper,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<PlaceBlockEvent>(PlaceBlockEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = Archetype.empty()

    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: PlaceBlockEvent,
    ) {
        if (event.isCancelled || !event.chunkGrid.isMainChunkGrid) return
        shaper.reshapeAround(event.chunkGrid, event.targetBlock)
    }
}

/**
 * The break half of [ShapePlaceSystem].
 */
class ShapeBreakSystem(
    private val shaper: BlockShaper,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<BreakBlockEvent>(BreakBlockEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = Archetype.empty()

    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: BreakBlockEvent,
    ) {
        if (event.isCancelled || !event.chunkGrid.isMainChunkGrid) return
        shaper.reshapeAround(event.chunkGrid, event.targetBlock)
    }
}
