package net.civhorizons.horizons.world.replacements

import com.hypixel.hytale.builtin.adventure.farming.interactions.UseCaptureCrateInteraction
import com.hypixel.hytale.builtin.adventure.farming.states.CoopBlock
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.block.BlockEntity
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.util.blockTypeAt
import net.civhorizons.horizons.world.interaction.BlockChangeEvent
import net.civhorizons.horizons.world.interaction.BlockChangeEvent.Cause
import net.civhorizons.horizons.world.interaction.refuseIfStopped
import org.joml.Vector3i

/**
 * The game's interaction for letting an animal out of a capture crate. Fires a [BlockChangeEvent] before putting it
 * in a coop. Beside any other block, it is only set free.
 */
class HorizonsUseCaptureCrateInteraction : UseCaptureCrateInteraction() {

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
        val isCoop = chunkGrid.blockTypeAt(targetBlock)
            ?.let { BlockEntity.declaresComponent(it, CoopBlock.getComponentType()) } ?: false
        if (isCoop && context.refuseIfStopped(commandBuffer, chunkGrid, targetBlock, Cause.TEND)) return
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }
}
