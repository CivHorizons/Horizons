package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.ChangeBlockInteraction
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.blockTypeAt
import org.joml.Vector3i

/**
 * The game's interaction for turning one block into another, like tilling soil. Reinforced blocks only change for
 * players who could break them in one go.
 *
 * A block's own reaction to being used, like a lever, is left alone.
 */
class ReinforcementChangeBlockInteraction(private val service: ReinforcementService) : ChangeBlockInteraction() {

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
        // Using a block already asks whether the player may
        val changes = type != InteractionType.Use && chunkGrid.blockTypeAt(targetBlock)?.id in blockTypeKeys.keys
        if (changes && service.refusesChange(chunkGrid, targetBlock, type, context, commandBuffer)) {
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    companion object {
        const val ID = "ChangeBlock"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementChangeBlockInteraction> =
            BuilderCodec.builder(
                ReinforcementChangeBlockInteraction::class.java,
                { ReinforcementChangeBlockInteraction(service) },
                ChangeBlockInteraction.CODEC,
            ).build()
    }
}
