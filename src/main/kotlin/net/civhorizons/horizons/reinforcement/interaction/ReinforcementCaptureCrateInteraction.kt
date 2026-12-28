package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.builtin.adventure.farming.interactions.UseCaptureCrateInteraction
import com.hypixel.hytale.builtin.adventure.farming.states.CoopBlock
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.block.BlockEntity
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.blockTypeAt
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.refuse
import org.joml.Vector3i

/**
 * The game's interaction for letting an animal out of a capture crate. Putting it in a reinforced coop needs the same
 * access as opening the coop. Beside any other block, it is only set free.
 */
class ReinforcementCaptureCrateInteraction(private val service: ReinforcementService) : UseCaptureCrateInteraction() {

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
        val isCoop = chunkGrid.blockTypeAt(targetBlock)
            ?.let { BlockEntity.declaresComponent(it, CoopBlock.getComponentType()) } ?: false
        val reason = player?.takeIf { isCoop }?.let { service.useRefusal(chunkGrid, targetBlock, it.uuid) }
        if (reason != null) {
            context.refuse(player, reason)
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    companion object {
        const val ID = "UseCaptureCrate"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementCaptureCrateInteraction> =
            BuilderCodec.builder(
                ReinforcementCaptureCrateInteraction::class.java,
                { ReinforcementCaptureCrateInteraction(service) },
                UseCaptureCrateInteraction.CODEC,
            ).build()
    }
}
