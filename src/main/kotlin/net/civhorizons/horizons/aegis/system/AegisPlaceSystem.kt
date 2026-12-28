package net.civhorizons.horizons.aegis.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.Order
import com.hypixel.hytale.component.dependency.SystemDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisAction
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.metrics.SystemMetrics
import net.civhorizons.horizons.metrics.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementPlaceSystem
import net.civhorizons.horizons.util.footprint
import net.civhorizons.horizons.util.refuse

/**
 * Aegis fields stop non-members placing blocks inside them. Runs before reinforcement, so
 * fortify mode takes no material for a placement that is stopped.
 */
class AegisPlaceSystem(
    private val service: AegisService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<PlaceBlockEvent>(PlaceBlockEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    override fun getDependencies(): Set<Dependency<EntityStore>> =
        setOf(SystemDependency(Order.BEFORE, ReinforcementPlaceSystem::class.java))

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: PlaceBlockEvent,
    ) {
        if (event.isCancelled || !event.chunkGrid.isMainChunkGrid) return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        // Stopping wears a field down, so only the first one it reaches into does
        val stopped = event.footprint().firstNotNullOfOrNull {
            service.stop(event.chunkGrid, it, playerRef.uuid, AegisAction.PLACE)
        } ?: return
        event.refuse()
        playerRef.sendMessage(service.stoppedMessage(stopped, AegisAction.PLACE))
    }
}
