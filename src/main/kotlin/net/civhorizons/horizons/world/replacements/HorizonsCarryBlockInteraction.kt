package net.civhorizons.horizons.world.replacements

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.CarryBlockInteraction
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.world.interaction.BlockChangeEvent
import net.civhorizons.horizons.world.interaction.BlockChangeEvent.Cause
import net.civhorizons.horizons.world.interaction.refuseIfStopped
import org.joml.Vector3i

/**
 * The game's interaction for picking a block up to carry it. Fires a [BlockChangeEvent] first.
 */
class HorizonsCarryBlockInteraction : CarryBlockInteraction() {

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
        // The game hands the block over before it breaks it, so a break stopped later would leave two
        if (context.refuseIfStopped(commandBuffer, chunkGrid, targetBlock, Cause.CARRY)) return
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }
}
