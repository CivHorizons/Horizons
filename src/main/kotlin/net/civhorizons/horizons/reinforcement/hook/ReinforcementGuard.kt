package net.civhorizons.horizons.reinforcement.hook

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import org.joml.Vector3i
import java.util.UUID

/**
 * Lets another module stop a block being newly reinforced, or taking up more space.
 */
interface ReinforcementGuard {
    /**
     * Why [player] may not reinforce a block covering [footprint] in [grid], or null to allow it. The block may not be
     * placed yet. Reinforcing again with another material, to the same group, isn't asked about.
     */
    fun reinforceRefusal(grid: ChunkGrid, footprint: Set<Vector3i>, player: UUID): Message?

    /**
     * Why [builder] may not make a block grow into [gained] in [grid], or null to allow it. Null for [builder] is a
     * change no player is known to have caused. If the block [isReinforced], what it gains will be too.
     */
    fun growthRefusal(grid: ChunkGrid, gained: Set<Vector3i>, builder: UUID?, isReinforced: Boolean): Message?
}
