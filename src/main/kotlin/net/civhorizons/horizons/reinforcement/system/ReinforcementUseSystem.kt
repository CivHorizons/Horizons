package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.SystemMetrics
import net.civhorizons.horizons.metrics.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.reinforcementTranslation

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

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: UseBlockEvent.Pre,
    ) {
        if (!event.chunkGrid.isMainChunkGrid) return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val location = service.store.locate(event.chunkGrid, event.targetBlock) ?: return
        if (location.isLoading) {
            event.isCancelled = true
            playerRef.sendMessage(reinforcementTranslation("loading"))
            return
        }
        val existing = service.store.get(location) ?: return

        if (!ReinforcementRules.canAccess(service.groupsApi.getGroup(existing.group), playerRef.uuid)) {
            event.isCancelled = true
            playerRef.sendMessage(reinforcementTranslation("use.locked"))
        }
    }
}
