package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.Archetype
import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.protocol.packets.interface_.NotificationStyle
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.MaterialConfig
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.State
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore.Location
import net.civhorizons.horizons.reinforcement.model.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ui.reinforcementTranslation
import net.civhorizons.horizons.util.footprintAt
import net.civhorizons.horizons.util.notify
import net.civhorizons.horizons.util.notifyRefusal

/**
 * Hits on blocks by entities: info mode, reinforce mode, and breaking reinforcements.
 *
 * Damage to a reinforced block goes into the reinforcement instead of the block, so it can't regenerate the way
 * vanilla block damage does.
 * The block's own health is only set to mirror the reinforcement's remaining fraction, so its cracks show progress.
 * [ReinforcementCrackSystem] keeps them there between hits.
 */
class ReinforcementDamageSystem(
    private val service: ReinforcementService,
    metrics: SystemMetrics,
) : TimedEntityEventSystem<DamageBlockEvent>(DamageBlockEvent::class.java, metrics) {

    // Every entity, so NPCs break reinforcements too
    override fun getQuery(): Query<EntityStore> = Archetype.empty()

    @Suppress("ReturnCount")
    override fun handle(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: DamageBlockEvent,
    ) {
        if (!event.chunkGrid.isMainChunkGrid) return
        val location = service.store.locate(event.chunkGrid, event.targetBlock) ?: return
        val playerRef = chunk.getComponent(index, PlayerRef.getComponentType())
        if (location.isLoading) {
            loading(location, event, commandBuffer, playerRef)
            return
        }
        val existing = service.store.get(location)

        if (playerRef != null) {
            val state = service.players[playerRef.uuid]
            if (state.mode == Mode.INFO) {
                event.isCancelled = true
                service.hits.record(playerRef.uuid, location.grid.world.name, existing)
                return
            }
            val materialId = event.itemInHand?.itemId
            val material = service.config.material(materialId)
            if (state.mode == Mode.REINFORCE && materialId != null && material != null) {
                event.isCancelled = true
                Reinforce(index, chunk, commandBuffer, playerRef, state, location).run(existing, materialId, material)
                return
            }
        }

        existing ?: return
        damage(existing, location, event, commandBuffer, playerRef)
    }

    /**
     * A hit on a block whose section's reinforcements haven't loaded. It might be reinforced, so it takes no
     * damage. Players checking or reinforcing it are told why.
     */
    private fun loading(
        location: Location,
        event: DamageBlockEvent,
        commandBuffer: CommandBuffer<EntityStore>,
        playerRef: PlayerRef?,
    ) {
        event.isCancelled = true
        val mode = playerRef?.let { service.players[it.uuid].mode }
        if (mode == Mode.INFO || mode == Mode.REINFORCE) {
            playerRef.notifyRefusal(reinforcementTranslation("loading"))
        } else {
            service.playBlocked(location, commandBuffer)
        }
    }

    private fun damage(
        existing: BlockReinforcement,
        location: Location,
        event: DamageBlockEvent,
        commandBuffer: CommandBuffer<EntityStore>,
        playerRef: PlayerRef?,
    ) {
        if (service.canBypass(existing.group, playerRef?.uuid)) {
            // Let the member mine it like any other block, [[ReinforcementBreakSystem]] removes the reinforcement
            return
        }

        val brokenThrough = service.damage(location, existing, event.damage)
        playerRef?.let { service.hits.record(it.uuid, location.grid.world.name, existing) }
        // The block's own damage mirrors the reinforcement. Cracks show how much is left
        event.damage = ReinforcementRules.crackDamage(event.currentDamage, existing)
        if (brokenThrough) {
            service.store.remove(location)
            playerRef?.notify(reinforcementTranslation("break.through"), NotificationStyle.Success)
        } else {
            service.store.markNeedsSaving(location)
            // A hit too small to deepen the cracks gets no vanilla hit effects, so give it the "can't break" ones
            if (event.damage == 0f) service.playBlocked(location, commandBuffer)
        }
    }

    /**
     * A player in reinforce mode hitting a block with a material.
     */
    private inner class Reinforce(
        private val index: Int,
        private val chunk: ArchetypeChunk<EntityStore>,
        private val commandBuffer: CommandBuffer<EntityStore>,
        private val playerRef: PlayerRef,
        private val state: State,
        private val location: Location,
    ) {
        fun run(existing: BlockReinforcement?, materialId: String, material: MaterialConfig) {
            if (!service.isReinforceable(location)) {
                playerRef.notifyRefusal(reinforcementTranslation("reinforce.notreinforceable"))
            } else if (existing != null) {
                replace(existing, materialId, material)
            } else {
                reinforceNew(materialId, material)
            }
        }

        @Suppress("ReturnCount")
        private fun reinforceNew(materialId: String, material: MaterialConfig) {
            val groupUuid = state.group
            val group = groupUuid?.let(service.groupsService::getActiveGroup)
            if (groupUuid == null || group == null) {
                playerRef.notifyRefusal(reinforcementTranslation("error.nogroup"))
                return
            }
            if (!ReinforcementRules.canReinforce(group, playerRef.uuid)) {
                playerRef.notifyRefusal(reinforcementTranslation("error.nopermission").param("group", group.path))
                return
            }
            val footprint = location.grid.footprintAt(location.origin)
            // Before the hooks, which can charge for an attempt they stop
            service.repairRefusal(location.grid, footprint)?.let {
                playerRef.notifyRefusal(it)
                return
            }
            service.hooks.reinforceRefusal(location.grid, footprint, playerRef.uuid)?.let {
                playerRef.notifyRefusal(it)
                return
            }
            if (!service.consume(commandBuffer, chunk, index, materialId)) return

            service.reinforce(location, groupUuid, materialId, material.strength)
            service.burst(playerRef, location, materialId)
            service.playReinforced(location, commandBuffer)
        }

        // Upgrading, downgrading, or topping up a block already reinforced to a group the player can reinforce to
        @Suppress("ReturnCount")
        private fun replace(existing: BlockReinforcement, materialId: String, material: MaterialConfig) {
            val group = service.groupsService.getGroup(existing.group)
            if (!ReinforcementRules.canReinforce(group, playerRef.uuid)) {
                playerRef.notifyRefusal(reinforcementTranslation("reinforce.alreadyreinforced"))
                return
            }
            if (!ReinforcementRules.shouldReplace(existing, materialId)) {
                service.hits.record(playerRef.uuid, location.grid.world.name, existing)
                return
            }
            service.repairRefusal(location.grid, location.grid.footprintAt(location.origin))?.let {
                playerRef.notifyRefusal(it)
                return
            }
            if (!service.consume(commandBuffer, chunk, index, materialId)) return

            // Not for the same material, or topping up would be free
            if (existing.material != materialId) {
                service.refund(commandBuffer, chunk, index, existing, playerRef)
            }
            val replacement = service.reinforce(location, existing.group, materialId, material.strength)
            // They may still be looking at what the old one had left
            service.hits.record(playerRef.uuid, location.grid.world.name, replacement)
            service.burst(playerRef, location, materialId)
            service.playReinforced(location, commandBuffer)
        }
    }
}
