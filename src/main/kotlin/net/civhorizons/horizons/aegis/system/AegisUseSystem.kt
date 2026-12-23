package net.civhorizons.horizons.aegis.system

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
import net.civhorizons.horizons.aegis.AegisKey
import net.civhorizons.horizons.aegis.AegisKind
import net.civhorizons.horizons.aegis.AegisRules
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.aegis.aegisTranslation
import net.civhorizons.horizons.aegis.displayName
import net.civhorizons.horizons.aegis.ui.AegisPage
import net.civhorizons.horizons.metrics.SystemMetrics
import net.civhorizons.horizons.metrics.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.system.ReinforcementUseSystem
import net.civhorizons.horizons.world.shape.baseBlockId

/**
 * Using an Aegis block opens its page, for members who can manage Aegis. Runs after reinforcement, which already turns
 * away players without Access.
 */
class AegisUseSystem(
    private val service: AegisService,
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
        val kind = AegisKind.ofBlock(baseBlockId(location.blockType?.id)) ?: return
        event.isCancelled = true

        fun reply(key: String) = playerRef.sendMessage(aegisTranslation(key).param("kind", kind.displayName()))

        val origin = location.origin
        val key = AegisKey(event.chunkGrid.world.worldConfig.uuid, origin.x, origin.y, origin.z)
        val aegis = service.at(key) ?: return reply("use.inactive")
        if (!AegisRules.canManage(service.group(aegis), playerRef.uuid)) return reply("use.notyours")

        val ref = chunk.getReferenceTo(index)
        val world = event.chunkGrid.world
        // Opened once the event is done with
        world.execute {
            if (!ref.isValid) return@execute
            val page = AegisPage(playerRef, service, world, key, aegis.id)
            ref.store.getComponent(ref, Player.getComponentType())?.pageManager?.openCustomPage(ref, ref.store, page)
        }
    }
}
