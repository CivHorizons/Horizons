package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.Archetype
import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.query.Query
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.SystemMetrics
import net.civhorizons.horizons.metrics.TimedEntityEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementConfig.MaterialConfig
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.Mode
import net.civhorizons.horizons.reinforcement.ReinforcementPlayerState.State
import net.civhorizons.horizons.reinforcement.ReinforcementRules
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.ReinforcementStore.Location
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.reinforcementTranslation
import net.civhorizons.horizons.util.footprintAt
import net.civhorizons.horizons.util.itemName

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
                playerRef.sendMessage(existing?.let(service::describe) ?: reinforcementTranslation("info.none"))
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
            playerRef.sendMessage(reinforcementTranslation("loading"))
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
        val group = service.groupsApi.getGroup(existing.group)
        val bypass = playerRef != null && service.players[playerRef.uuid].bypass
        if (playerRef != null && ReinforcementRules.canBypass(group, playerRef.uuid, bypass)) {
            // Let the member mine it like any other block, [[ReinforcementBreakSystem]] removes the reinforcement
            return
        }

        val brokenThrough = ReinforcementRules.applyDamage(existing, event.damage)
        // The block's own damage mirrors the reinforcement. Cracks show how much is left
        event.damage = ReinforcementRules.crackDamage(event.currentDamage, existing)
        if (brokenThrough) {
            service.store.remove(location)
            playerRef?.sendMessage(reinforcementTranslation("break.through"))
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
                playerRef.sendMessage(reinforcementTranslation("reinforce.notreinforceable"))
            } else if (existing != null) {
                replace(existing, materialId, material)
            } else {
                reinforceNew(materialId, material)
            }
        }

        @Suppress("ReturnCount")
        private fun reinforceNew(materialId: String, material: MaterialConfig) {
            val groupUuid = state.group
            val group = groupUuid?.let(service.groupsApi::getActiveGroup)
            if (groupUuid == null || group == null) {
                playerRef.sendMessage(reinforcementTranslation("error.nogroup"))
                return
            }
            if (!ReinforcementRules.canReinforce(group, playerRef.uuid)) {
                playerRef.sendMessage(reinforcementTranslation("error.nopermission").param("group", group.path))
                return
            }
            service.store.refusal(location.grid, location.grid.footprintAt(location.origin), playerRef)?.let {
                playerRef.sendMessage(it)
                return
            }
            if (!service.consume(commandBuffer, chunk, index, materialId)) return

            service.reinforce(location, groupUuid, materialId, material.strength)
            service.burst(playerRef, location, materialId)
            service.playReinforced(location, commandBuffer)
            playerRef.sendMessage(
                reinforcementTranslation("reinforce.done")
                    .param("material", itemName(materialId))
                    .param("group", group.path),
            )
        }

        // Upgrading, downgrading, or topping up a block already reinforced to a group the player can reinforce to
        @Suppress("ReturnCount")
        private fun replace(existing: BlockReinforcement, materialId: String, material: MaterialConfig) {
            val group = service.groupsApi.getGroup(existing.group)
            if (!ReinforcementRules.canReinforce(group, playerRef.uuid)) {
                playerRef.sendMessage(reinforcementTranslation("reinforce.alreadyreinforced"))
                return
            }
            if (!ReinforcementRules.shouldReplace(existing, materialId)) {
                playerRef.sendMessage(service.describe(existing))
                return
            }
            if (!service.consume(commandBuffer, chunk, index, materialId)) return

            // Only an undamaged reinforcement gives its material back, or topping up would be free
            if (existing.material != materialId && existing.health >= existing.maxHealth) {
                service.refund(commandBuffer, chunk, index, existing.material, playerRef)
            }
            service.reinforce(location, existing.group, materialId, material.strength)
            service.burst(playerRef, location, materialId)
            service.playReinforced(location, commandBuffer)
            playerRef.sendMessage(
                reinforcementTranslation("reinforce.done")
                    .param("material", itemName(materialId))
                    .param("group", group?.path.orEmpty()),
            )
        }
    }
}
