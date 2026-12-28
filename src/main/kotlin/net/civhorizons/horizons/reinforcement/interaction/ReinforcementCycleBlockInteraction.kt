package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.codec.builder.BuilderCodec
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
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.blockTypeAt
import org.joml.Vector3i

/**
 * The game's interaction for swapping a block for the next in its set, like a builder's hammer does. Reinforced blocks
 * only change for players who could break them in one go.
 */
class ReinforcementCycleBlockInteraction(private val service: ReinforcementService) : CycleBlockGroupInteraction() {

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
        if (changes && service.refusesChange(chunkGrid, targetBlock, type, context, commandBuffer)) {
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, heldItemStack, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    companion object {
        const val ID = "CycleBlockGroup"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementCycleBlockInteraction> =
            BuilderCodec.builder(
                ReinforcementCycleBlockInteraction::class.java,
                { ReinforcementCycleBlockInteraction(service) },
                CycleBlockGroupInteraction.CODEC,
            ).build()
    }
}
