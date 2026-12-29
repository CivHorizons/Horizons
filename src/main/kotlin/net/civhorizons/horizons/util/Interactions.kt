package net.civhorizons.horizons.util

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.component.Ref
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore

/**
 * Who is behind this interaction: the entity carrying it out, or the one that thing belongs to, like whoever threw a
 * projectile.
 */
val InteractionContext.actor: Ref<EntityStore> get() = owningEntity ?: entity

/**
 * The player behind this interaction, or null if it isn't a player's.
 */
fun InteractionContext.player(commandBuffer: CommandBuffer<EntityStore>): PlayerRef? =
    commandBuffer.getComponent(actor, PlayerRef.getComponentType())
