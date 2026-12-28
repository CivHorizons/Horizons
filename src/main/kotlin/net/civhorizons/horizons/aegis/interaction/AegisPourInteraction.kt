package net.civhorizons.horizons.aegis.interaction

import com.hypixel.hytale.codec.builder.BuilderCodec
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
import net.civhorizons.horizons.aegis.AegisAction
import net.civhorizons.horizons.aegis.AegisService
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.refuse
import org.joml.Vector3i

/**
 * The game's interaction for pouring out a fluid, which Aegis fields stop like placing a block. It can't be poured into
 * the space of a reinforced block either, such as a door.
 */
class AegisPourInteraction(
    private val service: AegisService,
    private val reinforcements: ReinforcementService,
) : PlaceFluidInteraction() {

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
        val player = context.player(commandBuffer)
        val target = pouredInto(chunkGrid, targetBlock, context)
        val refusal = player?.takeIf { chunkGrid.isMainChunkGrid }
            ?.let { service.stop(chunkGrid, target, it.uuid, AegisAction.PLACE) }
            ?.let { service.stoppedMessage(it, AegisAction.PLACE) }
            ?: reinforcements.changeRefusal(chunkGrid, target, player?.uuid)
        if (refusal != null) {
            context.refuse(player, refusal)
            return
        }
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

    companion object {
        const val ID = "PlaceFluid"

        fun codec(
            service: AegisService,
            reinforcements: ReinforcementService,
        ): BuilderCodec<AegisPourInteraction> = BuilderCodec.builder(
            AegisPourInteraction::class.java,
            { AegisPourInteraction(service, reinforcements) },
            PlaceFluidInteraction.CODEC,
        ).build()
    }
}
