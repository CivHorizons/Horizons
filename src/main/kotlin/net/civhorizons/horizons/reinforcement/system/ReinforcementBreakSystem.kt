package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.Archetype
import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.SystemMetrics
import net.civhorizons.horizons.metrics.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.reinforcementTranslation

/**
 * The final break of a block by an entity.
 *
 * Survival damage never gets here on a reinforcement, since [[ReinforcementDamageSystem]] eats them.
 * This really just stops creative breaks, block replacement, and pickup.
 *
 * A bypassing member's break removes the reinforcement and gives the material back.
 *
 * Nothing breaks while the section's reinforcements are still loading.
 */
class ReinforcementBreakSystem(
    private val service: ReinforcementService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<BreakBlockEvent>(BreakBlockEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = Archetype.empty()

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: BreakBlockEvent,
    ) {
        if (!event.chunkGrid.isMainChunkGrid) {
            return
        }

        val location = service.store.locate(event.chunkGrid, event.targetBlock) ?: return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType())
        if (location.isLoading) {
            event.isCancelled = true
            playerRef?.sendMessage(reinforcementTranslation("loading"))
            return
        }
        val existing = service.store.get(location)
        if (existing == null) {
            playerRef?.let { service.builders.building(event.chunkGrid.world, it) }
            return
        }

        val group = service.groupsApi.getGroup(existing.group)
        val bypass = playerRef != null && service.players[playerRef.uuid].bypass

        if (playerRef != null && ReinforcementRules.canBypass(group, playerRef.uuid, bypass)) {
            service.builders.building(event.chunkGrid.world, playerRef)
            service.store.remove(location)
            service.refund(commandBuffer, chunk, index, existing.material, playerRef)
            return
        }

        event.isCancelled = true
        // A player without bypass breaking it in creative, replacing it, or picking it up.
        playerRef?.sendMessage(reinforcementTranslation("break.reinforced"))
    }
}
