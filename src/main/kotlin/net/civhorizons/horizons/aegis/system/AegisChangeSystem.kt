package net.civhorizons.horizons.aegis.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.Order
import com.hypixel.hytale.component.dependency.SystemDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.aegis.model.AegisAction
import net.civhorizons.horizons.aegis.ui.aegisTranslation
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementChangeSystem
import net.civhorizons.horizons.world.event.BlockChangeEvent
import net.civhorizons.horizons.world.event.BlockChangeEvent.Cause

/**
 * Aegis fields that stop placing stop what amounts to it as well: filling up a half block, and moving fluids with a
 * bucket. Runs before reinforcement, as [AegisPlaceSystem] does.
 */
class AegisChangeSystem(
    private val service: AegisService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<BlockChangeEvent>(BlockChangeEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    override fun getDependencies(): Set<Dependency<EntityStore>> =
        setOf(SystemDependency(Order.BEFORE, ReinforcementChangeSystem::class.java))

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: BlockChangeEvent,
    ) {
        if (!event.chunkGrid.isMainChunkGrid) return
        val reason = when (event.cause) {
            Cause.FILL, Cause.POUR -> "stopped.place"
            Cause.SCOOP -> "stopped.scoop"
            Cause.TRANSFORM, Cause.CARRY, Cause.TEND -> return
        }
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val stopped = service.stop(event.chunkGrid, event.targetBlock, playerRef.uuid, AegisAction.PLACE) ?: return
        event.refuse(aegisTranslation(reason).param("group", stopped.group.path))
    }
}
