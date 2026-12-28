package net.civhorizons.horizons.reinforcement.interaction

import com.hypixel.hytale.codec.builder.BuilderCodec
import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.math.util.MathUtil
import com.hypixel.hytale.protocol.BlockMaterial
import com.hypixel.hytale.protocol.InteractionState
import com.hypixel.hytale.protocol.InteractionType
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple
import com.hypixel.hytale.server.core.entity.InteractionContext
import com.hypixel.hytale.server.core.inventory.ItemStack
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent
import com.hypixel.hytale.server.core.modules.interaction.BlockHarvestUtils
import com.hypixel.hytale.server.core.modules.interaction.DoorBlockUtils
import com.hypixel.hytale.server.core.modules.interaction.DoorBlockUtils.DoorState
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.DoorInteraction
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings
import com.hypixel.hytale.server.core.universe.world.SoundUtil
import com.hypixel.hytale.server.core.universe.world.World
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import net.civhorizons.horizons.reinforcement.ReinforcementService
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.player
import org.joml.Vector3d
import org.joml.Vector3i

/**
 * The game's door interaction, which opens both halves of a double door at once. A half the player may not open stays
 * as it is, and only the one they used moves.
 */
class ReinforcementDoorInteraction(private val service: ReinforcementService) : DoorInteraction() {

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
        if (player == null || otherHalf == null || service.useRefusal(chunkGrid, otherHalf, player.uuid) == null) {
            super.interactWithBlock(
                world, commandBuffer, type, context, itemInHand, chunkGrid, targetBlock, cooldownHandler,
            )
            return
        }

        val target = targetState(door, context, commandBuffer)
        if (target == null) {
            context.state.state = InteractionState.Failed
        } else {
            door.moveTo(target, commandBuffer)?.let { playSound(door, it, context, commandBuffer) }
        }
    }

    /**
     * The state using [door] puts it in: shut if it's open, otherwise away from the player, or towards them when
     * something is in the way. Null if it can't move.
     */
    private fun targetState(
        door: Door,
        context: InteractionContext,
        commandBuffer: CommandBuffer<EntityStore>,
    ): DoorState? {
        val from = commandBuffer.getComponent(context.entity, TransformComponent.getComponentType())?.position
        val wanted = when {
            door.state != DoorState.CLOSED -> DoorState.CLOSED
            !isHorizontal && from != null && DoorBlockUtils.isInFrontOfDoor(door.position, door.yaw, from) ->
                DoorState.OPENED_OUT
            else -> DoorState.OPENED_IN
        }
        val opposite = DoorBlockUtils.getOppositeDoorState(wanted)
        return when {
            door.canMoveTo(wanted) -> wanted
            !isHorizontal && door.canMoveTo(opposite) -> opposite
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

    /**
     * One door, as it was when it was used.
     */
    private class Door(
        val grid: ChunkGrid,
        val position: Vector3i,
        val blockType: BlockType,
        val rotation: Int,
    ) {
        val yaw: Rotation = RotationTuple.get(rotation).yaw()
        val state: DoorState = DoorState.fromBlockState(blockType.getStateForBlock(blockType))

        // Every state of a door has its own hitbox, so the game compares doors by the one their item places
        fun closedHitboxIndex(): Int? = closedHitboxIndex(blockType)

        fun closedHitbox(): BlockBoundingBoxes? =
            closedHitboxIndex()?.let { BlockBoundingBoxes.getAssetMap().getAsset(it) }

        /**
         * Where the game finds the door that moves along with this one: a mirrored door of the same size beside it,
         * open as far the other way.
         */
        @Suppress("ReturnCount")
        fun otherHalf(): Vector3i? {
            val unrotated = closedHitbox()?.get(Rotation.None, Rotation.None, Rotation.None) ?: return null
            val width = unrotated.boundingBox.max.x.toInt()
            val offset = MathUtil.rotateVectorYAxis(Vector3i(width * 2 - 1, 0, 0), yaw.degrees, false)
            val position = Vector3i(position).add(offset)

            val other = getDoorAtPosition(grid, position.x, position.y, position.z, yaw.flip()) ?: return null
            val isOrigin = grid.blocksAt(position)
                ?.getFiller(position.x, position.y, position.z) == FillerBlockUtil.NO_FILLER
            val moves = isOrigin && other.doorState == DoorBlockUtils.getOppositeDoorState(state) &&
                closedHitboxIndex(other.blockType) == closedHitboxIndex()
            return position.takeIf { moves }
        }

        fun canMoveTo(target: DoorState): Boolean =
            DoorBlockUtils.canOpenDoor(grid, position, DoorBlockUtils.getInteractionState(state, target))

        /**
         * The block the door became, or null if it couldn't change.
         */
        @Suppress("ReturnCount")
        fun moveTo(target: DoorState, commandBuffer: CommandBuffer<EntityStore>): BlockType? {
            val sectionRef = grid.getChunkSectionReferenceAtBlock(position.x, position.y, position.z) ?: return null
            val blocks = grid.blocksAt(position) ?: return null
            val section = grid.store.getComponent(sectionRef, ChunkSection.getComponentType()) ?: return null
            val interactionState = DoorBlockUtils.getInteractionState(state, target)
            val moved = blockType.getBlockForState(interactionState) ?: return null

            breakSoftBlocks(moved, commandBuffer)
            BlockOperations.setBlockInteractionState(
                grid, sectionRef, position.x, position.y, position.z, blockType, interactionState, false,
            )
            // Fluids flow in where the door was, and are pushed out of where it is now
            for (type in listOf(blockType, moved)) {
                BlockOperations.updateBlockArea(
                    grid, section, blocks, type, rotation, position.x, position.y, position.z,
                )
            }
            return moved
        }

        /**
         * Break the plants and other soft blocks where [moved] will stand, so they drop their items.
         */
        private fun breakSoftBlocks(moved: BlockType, commandBuffer: CommandBuffer<EntityStore>) {
            val hitbox = BlockBoundingBoxes.getAssetMap().getAsset(moved.hitboxTypeIndex)?.get(rotation) ?: return
            FillerBlockUtil.forEachFillerBlock(hitbox) { x, y, z ->
                if (x != 0 || y != 0 || z != 0) breakIfSoft(Vector3i(position).add(x, y, z), commandBuffer)
            }
        }

        @Suppress("ReturnCount")
        private fun breakIfSoft(soft: Vector3i, commandBuffer: CommandBuffer<EntityStore>) {
            val sectionRef = grid.getChunkSectionReferenceAtBlock(soft.x, soft.y, soft.z) ?: return
            val blocks = grid.blocksAt(soft) ?: return
            val type = BlockType.getAssetMap().getAsset(blocks.get(soft.x, soft.y, soft.z)) ?: return
            if (type == BlockType.EMPTY || type.material != BlockMaterial.Empty) return
            BlockHarvestUtils.naturallyRemoveBlockByPhysics(
                soft,
                type,
                blocks.getFiller(soft.x, soft.y, soft.z),
                SetBlockSettings.PERFORM_BLOCK_UPDATE or SetBlockSettings.NO_SEND_AUDIO or SetBlockSettings.PHYSICS,
                sectionRef,
                commandBuffer,
                grid.store,
            )
        }

        /**
         * Show that something is in the door's way.
         */
        fun rattle() {
            val sectionRef = grid.getChunkSectionReferenceAtBlock(position.x, position.y, position.z) ?: return
            BlockOperations.setBlockInteractionState(
                grid, sectionRef, position.x, position.y, position.z, blockType, DOOR_BLOCKED, false,
            )
        }

        companion object {
            @Suppress("ReturnCount")
            fun at(grid: ChunkGrid, position: Vector3i): Door? {
                val blocks = grid.blocksAt(position) ?: return null
                val blockType = BlockType.getAssetMap().getAsset(blocks.get(position.x, position.y, position.z))
                    ?: return null
                return Door(grid, position, blockType, blocks.getRotationIndex(position.x, position.y, position.z))
            }

            private fun closedHitboxIndex(blockType: BlockType): Int? =
                blockType.item?.let { BlockType.getAssetMap().getAsset(it.id) }?.hitboxTypeIndex
        }
    }

    companion object {
        const val ID = "Door"

        private const val DOOR_BLOCKED = "DoorBlocked"

        fun codec(service: ReinforcementService): BuilderCodec<ReinforcementDoorInteraction> = BuilderCodec.builder(
            ReinforcementDoorInteraction::class.java,
            { ReinforcementDoorInteraction(service) },
            DoorInteraction.CODEC,
        ).build()
    }
}
