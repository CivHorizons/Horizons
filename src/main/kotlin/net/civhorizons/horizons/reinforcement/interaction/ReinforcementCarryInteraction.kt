package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.CarryBlockInteraction
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.refuse
import org.joml.Vector3i

/**
 * The game's interaction for picking a block up to carry it. Reinforced blocks are only carried off by players who
 * could break them in one go.
 */
class ReinforcementCarryInteraction(private val service: ReinforcementService) : CarryBlockInteraction() {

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
        // The game hands the block over before it breaks it, so a break stopped later would leave two
        val reason = service.changeRefusal(chunkGrid, targetBlock, player?.uuid)
        if (reason != null) {
            context.refuse(player, reason)
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    companion object {
        const val ID = "CarryBlock"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementCarryInteraction> = BuilderCodec.builder(
            ReinforcementCarryInteraction::class.java,
            { ReinforcementCarryInteraction(service) },
            CarryBlockInteraction.CODEC,
        ).build()
    }
}
