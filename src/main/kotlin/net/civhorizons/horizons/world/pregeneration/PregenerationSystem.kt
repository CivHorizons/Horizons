package net.civhorizons.horizons.world.pregeneration

import com.hypixel.hytale.component.Store
import com.hypixel.hytale.component.system.tick.TickingSystem
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore

/**
 * Drives [service] from the world's ticks.
 */
class PregenerationSystem(private val service: PregenerationService) : TickingSystem<ChunkStore>() {

    override fun tick(dt: Float, systemIndex: Int, store: Store<ChunkStore>) = service.tick(store)
}
