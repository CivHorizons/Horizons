package net.civhorizons.horizons.surveillance.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.dependency.Dependency
import com.hypixel.hytale.component.dependency.Order
import com.hypixel.hytale.component.dependency.SystemDependency
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementUseSystem
import net.civhorizons.horizons.surveillance.SurveillanceService
import net.civhorizons.horizons.surveillance.model.SurveillanceKind
import net.civhorizons.horizons.surveillance.model.SurveillanceRules
import net.civhorizons.horizons.surveillance.ui.SurveillancePage
import net.civhorizons.horizons.surveillance.ui.displayName
import net.civhorizons.horizons.surveillance.ui.surveillanceTranslation
import net.civhorizons.horizons.util.notifyRefusal

/**
 * Using a Sentry or Sentinel opens its page, for members who can read its log or manage it. Runs after
 * reinforcement, which already turns away players without Access.
 */
class SurveillanceUseSystem(
    private val service: SurveillanceService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<UseBlockEvent.Pre>(UseBlockEvent.Pre::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    override fun getDependencies(): Set<Dependency<EntityStore>> =
        setOf(SystemDependency(Order.AFTER, ReinforcementUseSystem::class.java))

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: UseBlockEvent.Pre,
    ) {
        if (event.isCancelled || !event.chunkGrid.isMainChunkGrid) return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val location = service.reinforcements.locate(event.chunkGrid, event.targetBlock) ?: return
        val kind = SurveillanceKind.ofBlock(location.blockType?.id) ?: return
        event.isCancelled = true

        fun reply(key: String) =
            playerRef.notifyRefusal(surveillanceTranslation(key).param("kind", kind.displayName()))

        if (service.isLoading(location)) return reply("use.loading")
        val found = service.at(location) ?: return reply("use.inactive")
        if (!SurveillanceRules.canOpen(service.group(found.block), playerRef.uuid)) return reply("use.notyours")

        val ref = chunk.getReferenceTo(index)
        val world = event.chunkGrid.world
        // Opened once the event is done with
        world.execute {
            if (!ref.isValid) return@execute
            val page = SurveillancePage(playerRef, service, world, found.key, found.block.id)
            ref.store.getComponent(ref, Player.getComponentType())?.pageManager?.openCustomPage(ref, ref.store, page)
        }
    }
}
