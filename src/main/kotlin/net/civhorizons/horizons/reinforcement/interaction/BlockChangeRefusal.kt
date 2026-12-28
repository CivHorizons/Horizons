package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.refuse
import net.civhorizons.horizons.util.resend
import org.joml.Vector3i

/**
 * Fail an interaction that would change the block at [position] when its reinforcement doesn't let the player break
 * it in one go.
 *
 * @return true if it was refused
 */
internal fun ReinforcementService.refusesChange(
    grid: ChunkGrid,
    position: Vector3i,
    type: InteractionType,
    context: InteractionContext,
    commandBuffer: CommandBuffer<EntityStore>,
): Boolean {
    val player = context.player(commandBuffer)
    val reason = changeRefusal(grid, position, player?.uuid) ?: return false
    // Only for something the player did on purpose, not for walking into a web
    context.refuse(player.takeIf { type == InteractionType.Primary || type == InteractionType.Secondary }, reason)
    // They may already see it changed
    grid.resend(position)
    return true
}
