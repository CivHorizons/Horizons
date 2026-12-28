package net.civhorizons.horizons.world.replacements

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.asset.type.item.config.BlockGroup
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.CycleBlockGroupInteraction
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
 * The game's interaction for swapping a block for the next in its set, like a builder's hammer does. Fires a
 * [BlockChangeEvent] first.
 */
class HorizonsCycleBlockGroupInteraction : CycleBlockGroupInteraction() {

    override fun interactWithBlock(
        world: World,
        commandBuffer: CommandBuffer<EntityStore>,
        type: InteractionType,
        context: InteractionContext,
        heldItemStack: ItemStack?,
        chunkGrid: ChunkGrid,
        targetBlock: Vector3i,
        cooldownHandler: CooldownHandler,
    ) {
        val changes = chunkGrid.blockTypeAt(targetBlock)?.item?.let { BlockGroup.findItemGroup(it) } != null
        if (changes &&
            context.refuseIfStopped(commandBuffer, chunkGrid, targetBlock, Cause.TRANSFORM, type.isDeliberate)
        ) {
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, heldItemStack, chunkGrid, targetBlock, cooldownHandler,
        )
    }
}
