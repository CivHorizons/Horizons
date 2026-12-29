package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.Archetype
import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.world.event.BlockChangeEvent
import net.civhorizons.horizons.world.event.BlockChangeEvent.Cause

/**
 * Reinforced blocks only change for players who could break them in one go, and are only tended by those who could use
 * them.
 */
class ReinforcementChangeSystem(
    private val service: ReinforcementService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<BlockChangeEvent>(BlockChangeEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = Archetype.empty()

    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: BlockChangeEvent,
    ) {
        val player = chunk.getComponent(index, PlayerRef.getComponentType())?.uuid
        val refusal = when (event.cause) {
            Cause.TRANSFORM, Cause.FILL, Cause.CARRY, Cause.POUR ->
                service.changeRefusal(event.chunkGrid, event.targetBlock, player)
            Cause.TEND -> service.useRefusal(event.chunkGrid, event.targetBlock, player)
            // The block itself stays as it is
            Cause.SCOOP -> null
        }
        refusal?.let(event::refuse)
    }
}
