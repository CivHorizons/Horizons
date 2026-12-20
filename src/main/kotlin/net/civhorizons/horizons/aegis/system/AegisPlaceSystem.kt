package net.civhorizons.horizons.aegis.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.Order
import com.hypixel.hytale.component.dependency.SystemDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.EntityEventSystem
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisAction
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.reinforcement.system.ReinforcementPlaceSystem

/**
 * Aegis fields stop non-members placing blocks, or placing Aegis blocks, inside them. Runs before reinforcement, so
 * fortify mode takes no material for a placement that is stopped.
 */
class AegisPlaceSystem(
    private val service: AegisService,
) : EntityEventSystem<EntityStore, PlaceBlockEvent>(PlaceBlockEvent::class.java) {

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
        val isAegis = service.config.typeOfBlock(event.itemInHand?.blockKey) != null
        val actions = if (isAegis) listOf(AegisAction.PLACE, AegisAction.AEGIS) else listOf(AegisAction.PLACE)
        for (action in actions) {
            val stopped = service.stop(event.chunkGrid, event.targetBlock, playerRef.uuid, action) ?: continue
            event.isCancelled = true
            playerRef.sendMessage(service.stoppedMessage(stopped, action))
            return
        }
    }
}
