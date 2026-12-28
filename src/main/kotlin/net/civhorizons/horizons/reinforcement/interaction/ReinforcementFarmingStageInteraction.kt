package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.builtin.adventure.farming.interactions.ChangeFarmingStageInteraction
import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.player
import net.civhorizons.horizons.util.refuse
import org.joml.Vector3i

/**
 * The game's interaction for setting how far something has grown. Baiting a fishing trap is one, and starts it
 * over. Reinforced ones need the same access as using them.
 */
class ReinforcementFarmingStageInteraction(
    private val service: ReinforcementService,
) : ChangeFarmingStageInteraction() {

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
        val reason = player?.let { service.useRefusal(chunkGrid, targetBlock, it.uuid) }
        if (reason != null) {
            context.refuse(player, reason)
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    companion object {
        const val ID = "ChangeFarmingStage"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementFarmingStageInteraction> =
            BuilderCodec.builder(
                ReinforcementFarmingStageInteraction::class.java,
                { ReinforcementFarmingStageInteraction(service) },
                ChangeFarmingStageInteraction.CODEC,
            ).build()
    }
}
