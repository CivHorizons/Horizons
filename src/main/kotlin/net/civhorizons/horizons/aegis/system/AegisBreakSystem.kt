package net.civhorizons.horizons.aegis.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.Order
import com.hypixel.hytale.component.dependency.SystemDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.component.system.EntityEventSystem
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisAction
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.reinforcement.system.ReinforcementBreakSystem

/**
 * Aegis fields stop non-members breaking blocks inside them. Runs after reinforcement, so a reinforced block, which
 * protects itself, costs the field nothing.
 *
 * The block is mined as usual, and only the final break is stopped: each block a player mines through is one attempt.
 */
class AegisBreakSystem(
    private val service: AegisService,
) : EntityEventSystem<EntityStore, BreakBlockEvent>(BreakBlockEvent::class.java) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    override fun getDependencies(): Set<Dependency<EntityStore>> =
        setOf(SystemDependency(Order.AFTER, ReinforcementBreakSystem::class.java))

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: BreakBlockEvent,
    ) {
        if (event.isCancelled || !event.chunkGrid.isMainChunkGrid) return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val stopped = service.stop(event.chunkGrid, event.targetBlock, playerRef.uuid, AegisAction.BREAK) ?: return
        event.isCancelled = true
        playerRef.sendMessage(service.stoppedMessage(stopped, AegisAction.BREAK))
    }
}
