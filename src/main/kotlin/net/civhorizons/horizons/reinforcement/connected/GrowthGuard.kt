package net.civhorizons.horizons.reinforcement.connected

import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import org.joml.Vector3i
import java.util.UUID

/**
 * Lets another module stop a block that changes shape taking up more space.
 */
fun interface GrowthGuard {
    /**
     * Why [builder] may not make a block grow into [gained] in [grid], or null to allow it. Null for [builder] is a
     * change no player is known to have caused. If the block [isReinforced], what it gains will be too.
     */
    fun refuseGrowth(grid: ChunkGrid, gained: Set<Vector3i>, builder: UUID?, isReinforced: Boolean): Message?
}
