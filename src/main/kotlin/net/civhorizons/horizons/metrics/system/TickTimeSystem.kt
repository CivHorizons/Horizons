package net.civhorizons.horizons.metrics.system

import com.hypixel.hytale.component.ComponentRegistry
import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.system.tick.TickingSystem
import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.Horizons

/**
 * Records how long each Horizons system that ticks in one kind of store took, as measured by Hytale.
 *
 * Hytale only gives out its measurements on the world thread. Systems that run after this one are a tick behind.
 */
class TickTimeSystem<S>(
    private val metrics: SystemMetrics,
    private val worldOf: (S) -> World,
) : TickingSystem<S>() {

    /**
     * Where the Horizons systems are in [data], which every world shares and Hytale replaces when systems change.
     */
    private class Found<S>(val data: ComponentRegistry.Data<S>, val indexes: List<Int>)

    // Worlds tick on their own threads. At worst two of them look the systems up at once.
    @Volatile
    private var found: Found<S>? = null

    override fun tick(dt: Float, systemIndex: Int, store: Store<S>) {
        // Not registry.data, which waits on a lock held while any world opens or closes. It only checks the thread, and
        // systems always tick on the right one.
        val data = store.registry._internal_getData()
        val current = found?.takeIf { it.data === data } ?: find(store, data).also { found = it }
        val world = worldOf(store.externalData)
        val measured = store.systemMetrics
        current.indexes.forEach { metrics.record(data.getSystem(it), world, measured[it].lastValue) }
    }

    private fun find(store: Store<S>, data: ComponentRegistry.Data<S>): Found<S> {
        val ticking = data.getSystemIndexesForType(store.registry.tickingSystemType)
        return Found(data, ticking.stream().filter { isOurs(data.getSystem(it)) }.boxed().toList())
    }

    private fun isOurs(system: Any) = system.javaClass.name.startsWith(HORIZONS_PACKAGE)

    private companion object {
        val HORIZONS_PACKAGE = "${Horizons::class.java.packageName}."
    }
}
