package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.SystemMetrics
import net.civhorizons.horizons.metrics.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.itemName
import net.civhorizons.horizons.reinforcement.reinforcementTranslation

/**
 * Fortify mode: every block a player places is reinforced to their group, using one material from their inventory.
 * Placement is refused rather than left unreinforced when they can't pay.
 */
class ReinforcementPlaceSystem(
    private val service: ReinforcementService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<PlaceBlockEvent>(PlaceBlockEvent::class.java, metrics) {

    override fun getQuery(): Query<EntityStore> = PlayerRef.getComponentType()

    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: PlaceBlockEvent,
    ) {
        if (event.isCancelled || !event.chunkGrid.isMainChunkGrid) return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType()) ?: return
        val location = service.store.locate(event.chunkGrid, event.targetBlock) ?: return
        // A stale reinforcement here can't be cleared until the section loads, and it would protect the new block
        if (location.isLoading) {
            event.isCancelled = true
            playerRef.sendMessage(reinforcementTranslation("loading"))
            return
        }
        // A reinforcement left behind by a block we couldn't see removed (fluids, physics) must not carry over to
        // the new block. Reading it drops it, since the spot is still empty.
        service.store.get(location)

        val state = service.players[playerRef.uuid]
        if (state.mode != Mode.FORTIFY) return

        val blockId = event.itemInHand?.blockKey ?: return
        if (blockId in service.config.nonReinforceableBlocks) return

        val group = state.group?.let(service.groupsApi::getActiveGroup)
        val materialId = state.fortifyMaterial
        val material = service.config.material(materialId)
        val refusal = when {
            group == null -> reinforcementTranslation("error.nogroup")
            !ReinforcementRules.canReinforce(group, playerRef.uuid) ->
                reinforcementTranslation("error.nopermission").param("group", group.path)
            materialId == null || material == null -> reinforcementTranslation("error.nomaterial")
            // Asked before paying, so a refused placement costs nothing
            else -> service.store.refusal(location, blockId, playerRef)
                ?: if (service.consume(commandBuffer, chunk, index, materialId)) {
                    null
                } else {
                    reinforcementTranslation("fortify.outofmaterial").param("material", itemName(materialId))
                }
        }
        if (refusal != null) {
            event.isCancelled = true
            playerRef.sendMessage(refusal)
            return
        }

        // The block isn't placed yet. If something later cancels the placement, the store drops this
        // reinforcement the next time it's read, since the block will still be empty.
        service.store.put(
            location,
            BlockReinforcement(
                group = group!!.uuid,
                material = materialId!!,
                health = material!!.strength,
                maxHealth = material.strength,
                blockId = blockId,
                createdAt = System.currentTimeMillis(),
            ),
        )
        service.burst(playerRef, location, materialId)
    }
}
