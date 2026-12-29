package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.notifyRefusal

/**
 * Locks reinforced blocks:
 *
 * Only members with Access can open chests, doors, benches, and anything else usable.
 */
class ReinforcementUseSystem(
    private val service: ReinforcementService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<UseBlockEvent.Pre>(UseBlockEvent.Pre::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: UseBlockEvent.Pre,
    ) {
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val refusal = service.useRefusal(event.chunkGrid, event.targetBlock, playerRef.uuid) ?: return
        event.isCancelled = true
        playerRef.notifyRefusal(refusal) {
            service.playLocked(event.chunkGrid, event.targetBlock, chunk.getReferenceTo(index), commandBuffer)
        }
    }
}
