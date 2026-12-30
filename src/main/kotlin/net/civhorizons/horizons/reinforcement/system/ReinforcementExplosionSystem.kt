package net.civhorizons.horizons.reinforcement.system

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.metrics.system.SystemMetrics
import net.civhorizons.horizons.metrics.system.TimedWorldEventSystem
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.model.ReinforcementRules

/**
 * Block damage with no entity behind it. Explosions. Their damage goes into the reinforcement instead of
 * the block. While a reinforced block stands, it also shields the blocks behind it.
 */
class ReinforcementExplosionSystem(
    private val service: ReinforcementService,
    metrics: SystemMetrics,
) : TimedWorldEventSystem<DamageBlockEvent>(DamageBlockEvent::class.java, metrics) {

    @Suppress("ReturnCount")
    override fun handle(store: Store<EntityStore>, commandBuffer: CommandBuffer<EntityStore>, event: DamageBlockEvent) {
        if (!event.chunkGrid.isMainChunkGrid) return
        val location = service.store.locate(event.chunkGrid, event.targetBlock) ?: return
        // Unknown blocks are protected
        if (location.isLoading) {
            event.isCancelled = true
            return
        }
        val existing = service.store.get(location) ?: return

        val damage = event.damage * service.config.explosionDamageMultiplier
        val brokenThrough = ReinforcementRules.applyDamage(existing, damage)
        if (damage > 0f) service.metrics.damaged(existing.material, brokenThrough)
        if (brokenThrough) {
            service.store.remove(location)
            event.damage = 0f
        } else {
            service.store.markNeedsSaving(location)
            event.isCancelled = true
        }
    }
}
