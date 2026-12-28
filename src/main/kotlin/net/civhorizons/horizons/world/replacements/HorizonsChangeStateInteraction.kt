package net.civhorizons.horizons.world.replacements

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.StateData
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.client.ChangeStateInteraction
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
 * The game's interaction for changing a block's state, like stacking a second half block on the first. Fires a
 * [BlockChangeEvent] first.
 *
 * A block's own reaction to being used or walked into, like a lamp or a trap, is left alone.
 */
class HorizonsChangeStateInteraction : ChangeStateInteraction() {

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
        val changes = type !in OWN_REACTIONS && changesState(chunkGrid, targetBlock)
        // The game's own mark for a change that stands in for placing a block
        val cause = if (requireBlockPlacement) Cause.FILL else Cause.TRANSFORM
        if (changes &&
            context.refuseIfStopped(commandBuffer, chunkGrid, targetBlock, cause, type.isDeliberate)
        ) {
            return
        }
        super.interactWithBlock(
            world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
        )
    }

    private fun changesState(grid: ChunkGrid, position: Vector3i): Boolean {
        val blockType = grid.blockTypeAt(position) ?: return false
        val target = stateKeys[blockType.getStateForBlock(blockType) ?: StateData.NULL_STATE_ID]
        // Tools try states most blocks don't have, like exploding, on every swing
        return target != null && blockType.getBlockKeyForState(target) != null
    }

    private companion object {
        // Using a block already asks whether the player may
        val OWN_REACTIONS = setOf(
            InteractionType.Use,
            InteractionType.CollisionEnter,
            InteractionType.Collision,
            InteractionType.CollisionLeave,
        )
    }
}
