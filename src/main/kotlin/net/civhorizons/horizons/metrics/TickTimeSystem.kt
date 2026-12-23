package net.civhorizons.horizons.metrics

import com.hypixel.hytale.component.ComponentRegistry
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.system.tick.TickingSystem
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.Horizons

/**
 * Records how long each Horizons system that ticks took, as measured by Hytale.
 *
 * Hytale only gives out its measurements on the world thread. Systems that run after this one are a tick behind.
 */
class TickTimeSystem(private val metrics: SystemMetrics) : TickingSystem<EntityStore>() {

    /**
     * Where the Horizons systems are in [data], which every world shares and Hytale replaces when systems change.
     */
    private class Found(val data: ComponentRegistry.Data<EntityStore>, val indexes: List<Int>)

    // Worlds tick on their own threads. At worst two of them look the systems up at once.
    @Volatile
    private var found: Found? = null

    override fun tick(dt: Float, systemIndex: Int, store: Store<EntityStore>) {
        val data = store.registry.data
        val current = found?.takeIf { it.data === data } ?: find(store, data).also { found = it }
        val world = store.externalData.world
        val measured = store.systemMetrics
        current.indexes.forEach { metrics.record(data.getSystem(it), world, measured[it].lastValue) }
    }

    private fun find(store: Store<EntityStore>, data: ComponentRegistry.Data<EntityStore>): Found {
        val ticking = data.getSystemIndexesForType(store.registry.tickingSystemType)
        return Found(data, ticking.stream().filter { isOurs(data.getSystem(it)) }.boxed().toList())
    }

    private fun isOurs(system: Any) = system.javaClass.name.startsWith(HORIZONS_PACKAGE)

    private companion object {
        val HORIZONS_PACKAGE = "${Horizons::class.java.packageName}."
    }
}
