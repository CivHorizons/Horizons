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
import net.civhorizons.horizons.reinforcement.reinforcementTranslation
import net.civhorizons.horizons.util.itemName
import org.joml.Vector3i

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
        val existing = service.store.get(location)
        val state = service.players[playerRef.uuid]
        // The event fires before the game checks the spot is free, so a block here might be reinforced already.
        if (existing != null) {
            val group = service.groupsApi.getGroup(existing.group)
            if (!ReinforcementRules.canBypass(group, playerRef.uuid, state.bypass)) {
                event.isCancelled = true
                playerRef.sendMessage(reinforcementTranslation("break.reinforced"))
                return
            }
        }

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

        // The placement can still fail
        val target = Vector3i(event.targetBlock)
        val before = location.blockType?.id
        val ref = chunk.getReferenceTo(index)
        event.chunkGrid.world.execute {
            val placed = service.store.locate(event.chunkGrid, target)
                ?.takeUnless { it.isLoading || it.isEmpty || it.blockType?.id == before }
                ?.takeIf { service.store.get(it) == null }
            if (placed != null) {
                service.reinforce(placed, group!!.uuid, materialId!!, material!!.strength)
                service.burst(playerRef, placed, materialId)
            } else if (ref.isValid) {
                service.giveBack(ref, materialId!!, playerRef)
            }
        }
    }
}
