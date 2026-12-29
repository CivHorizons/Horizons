package net.civhorizons.horizons.world.event

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionState
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.util.actor
import net.civhorizons.horizons.util.notifyRefusal
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.resend
import org.joml.Vector3i

/**
 * Fire a [BlockChangeEvent] for the block at [position], and fail this interaction if it is cancelled.
 *
 * @param tellsWhy whether the player is told what stopped them
 * @return true if it was cancelled
 */
internal fun InteractionContext.refuseIfStopped(
    commandBuffer: CommandBuffer<EntityStore>,
    grid: ChunkGrid,
    position: Vector3i,
    cause: BlockChangeEvent.Cause,
    tellsWhy: Boolean = true,
): Boolean {
    val event = BlockChangeEvent(grid, position, cause)
    commandBuffer.invoke(actor, event)
    if (!event.isCancelled) return false

    state.state = InteractionState.Failed
    event.refusal?.takeIf { tellsWhy }?.let { player(commandBuffer)?.notifyRefusal(it) }
    // They may already see it changed
    grid.resend(position)
    return true
}

/**
 * Whether this is something a player did on purpose, unlike walking into a web.
 */
internal val InteractionType.isDeliberate: Boolean
    get() = this == InteractionType.Primary || this == InteractionType.Secondary
