package net.civhorizons.horizons.world.replacements

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockFace
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid
import com.hypixel.hytale.server.core.asset.type.fluid.FluidTicker
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.PlaceFluidInteraction
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.world.interaction.BlockChangeEvent
import net.civhorizons.horizons.world.interaction.BlockChangeEvent.Cause
import net.civhorizons.horizons.world.interaction.refuseIfStopped
import org.joml.Vector3i

/**
 * The game's interaction for pouring out a fluid. Fires a [BlockChangeEvent] first, for the space it goes into.
 */
class HorizonsPlaceFluidInteraction : PlaceFluidInteraction() {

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
        val target = pouredInto(chunkGrid, targetBlock, context)
        if (context.refuseIfStopped(commandBuffer, chunkGrid, target, Cause.POUR)) return
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    /**
     * Where the game puts the fluid: inside [clicked] if there's room, otherwise against the face that was clicked.
     */
    private fun pouredInto(grid: ChunkGrid, clicked: Vector3i, context: InteractionContext): Vector3i {
        val fluid = Fluid.getAssetMap().getAsset(Fluid.getFluidIdOrUnknown(fluidKey, "Unknown fluid: %s", fluidKey))
        val blocks = grid.blocksAt(clicked)
        val fits = fluid == null || fluid.ticker.canOccupySolidBlocks() || blocks == null ||
            FluidTicker.canPlaceFluidInside(blocks, clicked.x, clicked.y, clicked.z)
        val face = context.clientState?.blockFace?.let { BlockFace.fromProtocolFace(it) }
        return if (fits || face == null) clicked else Vector3i(clicked).add(face.direction)
    }
}
