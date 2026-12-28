package net.civhorizons.horizons.reinforcement.fluid

import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import org.joml.Vector3i

/**
 * Lets another module keep fluids out of a space.
 */
fun interface FlowGuard {
    /**
     * Whether a fluid at [from] may not flow into [to], right beside or below it, in [grid]. Asked on any thread, for
     * every fluid that flows.
     */
    fun stopsFlow(grid: ChunkGrid, from: Vector3i, to: Vector3i): Boolean
}
