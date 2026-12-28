package net.civhorizons.horizons.reinforcement.replacements

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.protocol.InteractionState
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.modules.interaction.DoorBlockUtils
import com.hypixel.hytale.server.core.modules.interaction.DoorBlockUtils.DoorState
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.DoorInteraction
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.reinforcement.door.Door
import net.civhorizons.horizons.util.player
import org.joml.Vector3d
import org.joml.Vector3i

/**
 * The game's door interaction, which opens both halves of a double door at once and knocks down plants and other soft
 * blocks in their way. A half the player may not open stays as it is, and only the one they used moves. A reinforced
 * soft block is in the way like a solid one.
 */
class HorizonsDoorInteraction(private val service: ReinforcementService) : DoorInteraction() {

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
        val door = Door.at(chunkGrid, targetBlock)
        val otherHalf = door?.otherHalf()
        val isLocked = otherHalf != null && service.useRefusal(chunkGrid, otherHalf.position, player?.uuid) != null
        val moving = if (isLocked) listOfNotNull(door) else listOfNotNull(door, otherHalf)
        if (door == null || !isLocked && moving.all { it.isClearOfReinforced() }) {
            super.interactWithBlock(
                world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
            )
            return
        }

        val target = targetState(moving, context, commandBuffer)
        if (target == null) {
            context.state.state = InteractionState.Failed
        } else {
            moving.drop(1).forEach { it.moveTo(mirrored(target), commandBuffer) }
            door.moveTo(target, commandBuffer)?.let { playSound(door, it, context, commandBuffer) }
        }
    }

    /**
     * The state the other half of a double door takes when the used one takes [state].
     */
    private fun mirrored(state: DoorState): DoorState =
        if (isHorizontal) state else DoorBlockUtils.getOppositeDoorState(state)

    /**
     * Whether nothing reinforced is anywhere this door could move to.
     */
    private fun Door.isClearOfReinforced(): Boolean {
        val targets = if (state == DoorState.CLOSED) OPEN_STATES else listOf(DoorState.CLOSED)
        return targets.all { service.store.isClear(grid, spaceFor(it)) }
    }

    private fun Door.canMoveTo(target: DoorState): Boolean =
        hasRoomFor(target) && service.store.isClear(grid, spaceFor(target))

    /**
     * The state using the first of [moving] puts it in: shut if it's open, otherwise away from the player, or towards
     * them when something is in the way of either half. Null if it can't move.
     */
    private fun targetState(
        moving: List<Door>,
        context: InteractionContext,
        commandBuffer: CommandBuffer<EntityStore>,
    ): DoorState? {
        val door = moving.first()
        val from = commandBuffer.getComponent(context.entity, TransformComponent.getComponentType())?.position
        val wanted = when {
            door.state != DoorState.CLOSED -> DoorState.CLOSED
            !isHorizontal && from != null && DoorBlockUtils.isInFrontOfDoor(door.position, door.yaw, from) ->
                DoorState.OPENED_OUT
            else -> DoorState.OPENED_IN
        }
        val opposite = DoorBlockUtils.getOppositeDoorState(wanted)
        fun canMove(target: DoorState) = door.canMoveTo(target) && moving.drop(1).all { it.canMoveTo(mirrored(target)) }
        return when {
            canMove(wanted) -> wanted
            !isHorizontal && canMove(opposite) -> opposite
            else -> {
                if (wanted != DoorState.CLOSED) door.rattle()
                null
            }
        }
    }

    private fun playSound(
        door: Door,
        moved: BlockType,
        context: InteractionContext,
        commandBuffer: CommandBuffer<EntityStore>,
    ) {
        val box = door.closedHitbox()?.get(door.rotation)?.boundingBox ?: return
        val center = Vector3d(box.middleX(), box.middleY(), box.middleZ()).add(Vector3d(door.position))
        SoundUtil.playSoundEvent3d(context.entity, door.grid, moved.interactionSoundEventIndex, center, commandBuffer)
    }

    private companion object {
        val OPEN_STATES = listOf(DoorState.OPENED_IN, DoorState.OPENED_OUT)
    }
}
