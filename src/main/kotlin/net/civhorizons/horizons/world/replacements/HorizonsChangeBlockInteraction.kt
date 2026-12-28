package net.civhorizons.horizons.world.replacements

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.ChangeBlockInteraction
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.util.blockTypeAt
import net.civhorizons.horizons.world.interaction.BlockChangeEvent
import net.civhorizons.horizons.world.interaction.BlockChangeEvent.Cause
import net.civhorizons.horizons.world.interaction.isDeliberate
import net.civhorizons.horizons.world.interaction.refuseIfStopped
import org.joml.Vector3i

/**
 * The game's interaction for turning one block into another, like tilling soil. Fires a [BlockChangeEvent] first.
 *
 * A block's own reaction to being used, like a lever, is left alone.
 */
class HorizonsChangeBlockInteraction : ChangeBlockInteraction() {

    override fun interactWithBlock(
        world: World,
        commandBuffer: CommandBuffer<EntityStore>,
        type: InteractionType,
        context: InteractionContext,
        itemInHand: ItemStack?,
        chunkGrid: ChunkGrid,
        targetBlock: Vector3i,
        cooldownHandler: CooldownHandler,
    ) {
        // Using a block already asks whether the player may
        val changes = type != InteractionType.Use && chunkGrid.blockTypeAt(targetBlock)?.id in blockTypeKeys.keys
        if (changes &&
            context.refuseIfStopped(commandBuffer, chunkGrid, targetBlock, Cause.TRANSFORM, type.isDeliberate)
        ) {
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }
}
