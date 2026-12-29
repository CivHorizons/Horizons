package net.civhorizons.horizons.metrics.system

import com.hypixel.hytale.component.ArchetypeChunk
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.system.EcsEvent
import com.hypixel.hytale.component.system.EntityEventSystem
import com.hypixel.hytale.component.system.WorldEventSystem
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore

/**
 * An [EntityEventSystem] whose time is measured, since Hytale only measures systems that tick.
 */
abstract class TimedEntityEventSystem<E : EcsEvent>(
    eventType: Class<E>,
    private val metrics: SystemMetrics,
) : EntityEventSystem<EntityStore, E>(eventType) {

    override fun handleInternal(
        index: Int,
        chunk: ArchetypeChunk<EntityStore>,
        store: Store<EntityStore>,
        commandBuffer: CommandBuffer<EntityStore>,
        event: E,
    ) {
        if (!shouldProcessEvent(event)) return
        val start = System.nanoTime()
        try {
            handle(index, chunk, store, commandBuffer, event)
        } finally {
            metrics.record(this, store.externalData.world, System.nanoTime() - start)
        }
    }
}

/**
 * A [WorldEventSystem] whose time is measured, since Hytale only measures systems that tick.
 */
abstract class TimedWorldEventSystem<E : EcsEvent>(
    eventType: Class<E>,
    private val metrics: SystemMetrics,
) : WorldEventSystem<EntityStore, E>(eventType) {

    override fun handleInternal(store: Store<EntityStore>, commandBuffer: CommandBuffer<EntityStore>, event: E) {
        if (!shouldProcessEvent(event)) return
        val start = System.nanoTime()
        try {
            handle(store, commandBuffer, event)
        } finally {
            metrics.record(this, store.externalData.world, System.nanoTime() - start)
        }
    }
}
