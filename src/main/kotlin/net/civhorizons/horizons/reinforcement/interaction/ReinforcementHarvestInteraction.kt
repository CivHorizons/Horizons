package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.builtin.adventure.farming.interactions.HarvestCropInteraction
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionState
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.resend
import org.joml.Vector3i

/**
 * The game's interaction for harvesting a crop. With a sickle, reinforced crops need the same access as harvesting
 * them by hand.
 */
class ReinforcementHarvestInteraction(private val service: ReinforcementService) : HarvestCropInteraction() {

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
        if (player != null && service.useRefusal(chunkGrid, targetBlock, player.uuid) != null) {
            // Without saying why, since one swing hits every crop in reach
            context.state.state = InteractionState.Failed
            chunkGrid.resend(targetBlock)
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    companion object {
        const val ID = "HarvestCrop"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementHarvestInteraction> = BuilderCodec.builder(
            ReinforcementHarvestInteraction::class.java,
            { ReinforcementHarvestInteraction(service) },
            HarvestCropInteraction.CODEC,
        ).build()
    }
}
