package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.Order
import com.hypixel.hytale.component.dependency.SystemDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementPlaceSystem
import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.model.LogAction
import net.civhorizons.horizons.surveillance.model.LogDetail
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.surveillance.ui.displayName
import net.civhorizons.horizons.surveillance.ui.surveillanceTranslation
import net.civhorizons.horizons.util.notify
import org.joml.Vector3i

/**
 * Sentinels log the blocks players place near them. Runs after reinforcement, so refused placements aren't logged.
 *
 * Placing a Sentry or Sentinel that stays unreinforced tells the player it does nothing yet.
 */
class SurveillancePlaceSystem(
    private val service: SurveillanceService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<PlaceBlockEvent>(PlaceBlockEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    override fun getDependencies(): Set<Dependency<EntityStore>> =
        setOf(SystemDependency(Order.AFTER, ReinforcementPlaceSystem::class.java))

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
        val target = event.targetBlock
        val blockId = event.itemInHand?.blockKey
        service.recordAround(
            event.chunkGrid.world, LogAction.PLACE, playerRef, target.x, target.y, target.z,
            LogDetail.ofBlock(blockId),
        )

        val kind = SurveillanceKind.ofBlock(blockId) ?: return
        val position = Vector3i(target)
        event.chunkGrid.world.execute {
            val location = service.reinforcements.locate(event.chunkGrid, position) ?: return@execute
            if (SurveillanceKind.ofBlock(location.blockType?.id) == kind && service.at(location) == null) {
                playerRef.notify(
                    surveillanceTranslation("place.inactive").param("kind", kind.displayName()),
                    NotificationStyle.Warning,
                )
            }
        }
    }
}
