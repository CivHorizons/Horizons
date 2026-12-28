package net.civhorizons.horizons.util

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionState
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore

/**
 * The player behind this interaction, including one carried out by something of theirs, like a projectile. Null if it
 * isn't a player's.
 */
fun InteractionContext.player(commandBuffer: CommandBuffer<EntityStore>): PlayerRef? =
    commandBuffer.getComponent(owningEntity ?: entity, PlayerRef.getComponentType())

/**
 * Fail this interaction, telling [player] why.
 */
fun InteractionContext.refuse(player: PlayerRef?, reason: Message) {
    state.state = InteractionState.Failed
    player?.sendMessage(reason)
}
