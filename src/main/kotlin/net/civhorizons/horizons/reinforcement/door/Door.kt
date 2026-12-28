package net.civhorizons.horizons.reinforcement.door

import com.hypixel.hytale.component.CommandBuffer
import com.hypixel.hytale.math.util.MathUtil
import com.hypixel.hytale.protocol.BlockMaterial
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.asset.type.blocktype.config.Rotation
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple
import com.hypixel.hytale.server.core.modules.interaction.BlockHarvestUtils
import com.hypixel.hytale.server.core.modules.interaction.DoorBlockUtils
import com.hypixel.hytale.server.core.modules.interaction.DoorBlockUtils.DoorState
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.DoorInteraction
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations
import com.hypixel.hytale.server.core.universe.world.chunk.section.ChunkSection
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore
import com.hypixel.hytale.server.core.util.FillerBlockUtil
import net.civhorizons.horizons.util.blockTypeAt
import net.civhorizons.horizons.util.blocksAt
import net.civhorizons.horizons.util.sectionAt
import net.civhorizons.horizons.util.setState
import net.civhorizons.horizons.util.spaceGained
import org.joml.Vector3i

/**
 * One door, as it was when it was used.
 */
internal class Door(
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
     * The door that the game moves along with this one: a mirrored door of the same size beside it, open as far the
     * other way.
     */
    @Suppress("ReturnCount")
    fun otherHalf(): Door? {
        val unrotated = closedHitbox()?.get(Rotation.None, Rotation.None, Rotation.None) ?: return null
        val width = unrotated.boundingBox.max.x.toInt()
        val offset = MathUtil.rotateVectorYAxis(Vector3i(width * 2 - 1, 0, 0), yaw.degrees, false)
        val position = Vector3i(position).add(offset)

        val other = DoorInteraction.getDoorAtPosition(grid, position.x, position.y, position.z, yaw.flip())
            ?: return null
        val isOrigin = grid.blocksAt(position)
            ?.getFiller(position.x, position.y, position.z) == FillerBlockUtil.NO_FILLER
        val moves = isOrigin && other.doorState == DoorBlockUtils.getOppositeDoorState(state) &&
            closedHitboxIndex(other.blockType) == closedHitboxIndex()
        return if (moves) at(grid, position) else null
    }

    /**
     * Whether nothing solid is in the way of moving to [target].
     */
    fun hasRoomFor(target: DoorState): Boolean =
        DoorBlockUtils.canOpenDoor(grid, position, DoorBlockUtils.getInteractionState(state, target))

    /**
     * Every position the door would newly cover by moving to [target].
     */
    fun spaceFor(target: DoorState): Set<Vector3i> =
        grid.spaceGained(position, blockType.getBlockForState(DoorBlockUtils.getInteractionState(state, target)))

    /**
     * The block the door became, or null if it couldn't change.
     */
    @Suppress("ReturnCount")
    fun moveTo(target: DoorState, commandBuffer: CommandBuffer<EntityStore>): BlockType? {
        val sectionRef = grid.sectionAt(position) ?: return null
        val blocks = grid.blocksAt(position) ?: return null
        val section = grid.store.getComponent(sectionRef, ChunkSection.getComponentType()) ?: return null
        val interactionState = DoorBlockUtils.getInteractionState(state, target)
        val moved = blockType.getBlockForState(interactionState) ?: return null

        breakSoftBlocks(moved, commandBuffer)
        grid.setState(position, blockType, interactionState)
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
        val sectionRef = grid.sectionAt(soft) ?: return
        val blocks = grid.blocksAt(soft) ?: return
        val type = grid.blockTypeAt(soft) ?: return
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
    fun rattle() = grid.setState(position, blockType, DOOR_BLOCKED)

    companion object {
        @Suppress("ReturnCount")
        fun at(grid: ChunkGrid, position: Vector3i): Door? {
            val blocks = grid.blocksAt(position) ?: return null
            val blockType = grid.blockTypeAt(position) ?: return null
            return Door(grid, position, blockType, blocks.getRotationIndex(position.x, position.y, position.z))
        }

        private fun closedHitboxIndex(blockType: BlockType): Int? =
            blockType.item?.let { BlockType.getAssetMap().getAsset(it.id) }?.hitboxTypeIndex
    }
}

private const val DOOR_BLOCKED = "DoorBlocked"
