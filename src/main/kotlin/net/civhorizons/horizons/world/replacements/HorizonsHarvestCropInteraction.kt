package net.civhorizons.horizons.world.replacements

import com.hypixel.hytale.builtin.adventure.farming.interactions.HarvestCropInteraction
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.world.interaction.BlockChangeEvent
import net.civhorizons.horizons.world.interaction.BlockChangeEvent.Cause
import net.civhorizons.horizons.world.interaction.refuseIfStopped
import org.joml.Vector3i

/**
 * The game's interaction for harvesting a crop. With a sickle, the game doesn't ask as it does by hand, so this
 * fires a [BlockChangeEvent] first.
 */
class HorizonsHarvestCropInteraction : HarvestCropInteraction() {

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
        // Without saying why, since one swing hits every crop in reach
        if (context.refuseIfStopped(commandBuffer, chunkGrid, targetBlock, Cause.TEND, tellsWhy = false)) return
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }
}
