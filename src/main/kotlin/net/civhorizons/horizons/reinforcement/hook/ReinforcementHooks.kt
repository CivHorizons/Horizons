package net.civhorizons.horizons.reinforcement.hook

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore
import org.joml.Vector3i
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Where other modules hook into reinforcement. Passes everything on to each of them, and the first refusal counts.
 */
class ReinforcementHooks : ReinforcementListener, ReinforcementGuard, FlowGuard {

    private val listeners = CopyOnWriteArrayList<ReinforcementListener>()
    private val guards = CopyOnWriteArrayList<ReinforcementGuard>()
    private val flowGuards = CopyOnWriteArrayList<FlowGuard>()

    fun addListener(listener: ReinforcementListener) {
        listeners.add(listener)
    }

    fun addGuard(guard: ReinforcementGuard) {
        guards.add(guard)
    }

    fun addFlowGuard(guard: FlowGuard) {
        flowGuards.add(guard)
    }

    override fun onReinforced(
        location: ReinforcementStore.Location,
        reinforcement: BlockReinforcement,
        previous: BlockReinforcement?,
    ) = listeners.forEach { it.onReinforced(location, reinforcement, previous) }

    override fun onRemoved(location: ReinforcementStore.Location, removed: BlockReinforcement) =
        listeners.forEach { it.onRemoved(location, removed) }

    override fun reinforceRefusal(grid: ChunkGrid, footprint: Set<Vector3i>, player: UUID): Message? =
        guards.firstNotNullOfOrNull { it.reinforceRefusal(grid, footprint, player) }

    override fun growthRefusal(
        grid: ChunkGrid,
        gained: Set<Vector3i>,
        builder: UUID?,
        isReinforced: Boolean,
    ): Message? = guards.firstNotNullOfOrNull { it.growthRefusal(grid, gained, builder, isReinforced) }

    override fun stopsFlow(grid: ChunkGrid, from: Vector3i, to: Vector3i): Boolean =
        flowGuards.any { it.stopsFlow(grid, from, to) }
}
