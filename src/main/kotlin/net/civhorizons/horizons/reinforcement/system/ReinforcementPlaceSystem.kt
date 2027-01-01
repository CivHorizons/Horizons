package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.model.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ui.reinforcementTranslation
import net.civhorizons.horizons.util.footprint
import net.civhorizons.horizons.util.footprintAt
import net.civhorizons.horizons.util.itemName
import net.civhorizons.horizons.util.notifyRefusal
import net.civhorizons.horizons.util.refuse
import org.joml.Vector3i

/**
 * Fortify mode: every block a player places is reinforced to their group, using one material from their inventory.
 * Placement is refused rather than left unreinforced when they can't pay. A block that joins up with one where they
 * can't reinforce is left unreinforced, and they get the material back.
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
        // The event fires before the game checks the spot is free, so blocks here might be reinforced already. It
        // breaks soft ones to make room, even if that is cancelled. A reinforcement left behind by a block we couldn't
        // see removed (fluids, physics) must not carry over to the new block, and looking drops it. That can't be done
        // until the section loads.
        event.footprint().firstNotNullOfOrNull {
            service.changeRefusal(event.chunkGrid, it, playerRef.uuid)
        }?.let {
            event.refuse()
            playerRef.notifyRefusal(it)
            return
        }

        service.builders.startBuilding(event.chunkGrid.world, playerRef)
        val state = service.players[playerRef.uuid]
        if (state.mode != Mode.FORTIFY) return

        val blockId = event.itemInHand?.blockKey ?: return
        if (blockId in service.config.nonReinforceableBlocks) return

        val group = state.group?.let(service.groupsService::getActiveGroup)
        val materialId = state.fortifyMaterial
        val material = service.config.material(materialId)
        val refusal = when {
            group == null -> reinforcementTranslation("error.nogroup")
            !ReinforcementRules.canReinforce(group, playerRef.uuid) ->
                reinforcementTranslation("error.nopermission").param("group", group.path)
            materialId == null || material == null -> reinforcementTranslation("error.nomaterial")
            // Asked before paying, so a refused placement costs nothing
            else -> service.repairRefusal(event.chunkGrid, event.footprint())
                ?: service.hooks.reinforceRefusal(event.chunkGrid, event.footprint(), playerRef.uuid)
                ?: if (service.consume(commandBuffer, chunk, index, materialId)) {
                    null
                } else {
                    reinforcementTranslation("fortify.outofmaterial").param("material", itemName(materialId))
                }
        }
        if (refusal != null) {
            event.refuse()
            playerRef.notifyRefusal(refusal)
            return
        }

        // The placement can still fail, or join up with the block beside it and cover more than was asked about
        val target = Vector3i(event.targetBlock)
        val before = location.blockType?.id
        val ref = chunk.getReferenceTo(index)
        event.chunkGrid.world.execute {
            val placed = service.store.locate(event.chunkGrid, target)
                ?.takeUnless { it.isLoading || it.isEmpty || it.blockType?.id == before }
                ?.takeIf { service.store.get(it) == null }
            val stopped = placed?.let {
                val footprint = it.grid.footprintAt(it.origin)
                service.repairRefusal(it.grid, footprint)
                    ?: service.hooks.reinforceRefusal(it.grid, footprint, playerRef.uuid)
            }
            stopped?.let(playerRef::notifyRefusal)
            if (placed != null && stopped == null) {
                service.reinforce(placed, group!!.uuid, materialId!!, material!!.strength)
                service.burst(playerRef, placed, materialId)
            } else if (ref.isValid) {
                service.giveBack(ref, materialId!!, playerRef)
            }
        }
    }
}
