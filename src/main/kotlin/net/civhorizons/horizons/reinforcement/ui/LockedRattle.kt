package net.civhorizons.horizons.reinforcement.ui

import com.hypixel.hytale.assetstore.AssetUpdateQuery
import com.hypixel.hytale.assetstore.RawAsset
import com.hypixel.hytale.assetstore.codec.ContainedAssetCodec
import com.hypixel.hytale.protocol.BlockPosition
import com.hypixel.hytale.protocol.packets.world.ServerSetBlock
import com.hypixel.hytale.protocol.packets.world.UpdateBlockDamage
import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock
import com.hypixel.hytale.server.core.modules.blockhealth.BlockHealth
import com.hypixel.hytale.server.core.modules.blockhealth.BlockHealthSection
import com.hypixel.hytale.server.core.universe.PlayerRef
import net.civhorizons.horizons.reinforcement.data.ReinforcementStore.Location
import net.civhorizons.horizons.util.blocksAt
import java.util.concurrent.TimeUnit

/**
 * Doors and chests shaking when they're locked, for the player who tried them only.
 *
 * The game can't animate a block on its own, only show another one. So each door and chest gets a copy of its closed
 * self that plays the animation, which the player is shown for a moment. It is never placed in the world.
 */
object LockedRattle {

    private const val PACK = "CivHorizons:Horizons"
    private const val SUFFIX = "_Horizons_Rattle"
    private const val DOOR_BLOCKED = "DoorBlocked"

    // A little longer than the animation
    private const val SHOWN_MS = 450L

    private val CLOSED_STATES = setOf(null, "CloseWindow", "CloseDoorIn", "CloseDoorOut", DOOR_BLOCKED)

    private val COPY = """
        {"CustomModelAnimation": "Blocks/Horizons/Locked_Rattle.blockyanim", "Looping": false}
    """.trimIndent()

    /**
     * Make the shaking copies of the doors and chests among [loaded].
     */
    fun addCopies(loaded: Collection<BlockType>, query: AssetUpdateQuery) {
        val copies = loaded.filter(::canRattle).map {
            RawAsset(
                null, copyId(it.id), it.id, 0, COPY.toCharArray(), it.data, ContainedAssetCodec.Mode.INJECT_PARENT,
            )
        }
        if (copies.isNotEmpty()) BlockType.getAssetStore().loadBuffersWithKeys(PACK, copies, query, true)
    }

    // Loading the copies announces them as loaded too, so they are left out
    private fun canRattle(type: BlockType): Boolean =
        !type.id.endsWith(SUFFIX) && !type.isState && type.customModel != null && type.data != null && opens(type)

    // Gates and trapdoors aren't marked as doors, but can be blocked like them
    private fun opens(type: BlockType): Boolean = type.isDoor ||
        type.getBlockKeyForState(DOOR_BLOCKED) != null ||
        type.blockEntity?.getComponent(ItemContainerBlock.getComponentType()) != null

    private fun copyId(id: String) = "*$id$SUFFIX"

    private fun baseOf(type: BlockType): String = type.defaultStateKey ?: type.id

    private fun indexOf(id: String): Int? = BlockType.getAssetMap().getIndex(id).takeIf { it != Int.MIN_VALUE }

    /**
     * Whether [type] is a door or chest, which rattles.
     */
    fun rattles(type: BlockType): Boolean = indexOf(copyId(baseOf(type))) != null

    /**
     * Shake the block at [location] for [playerRef], if it's a closed door or chest.
     */
    @Suppress("ReturnCount")
    fun shake(playerRef: PlayerRef, location: Location) {
        val type = location.blockType ?: return
        val copy = indexOf(copyId(baseOf(type))) ?: return
        if (type.currentInteractionState !in CLOSED_STATES) return
        val shown = blockAt(location) ?: return

        show(playerRef, location, copy)
        val world = location.grid.world
        HytaleServer.get().taskScheduler.schedule({
            if (world.isAlive) world.execute { stop(playerRef, location, shown, baseOf(type)) }
        }, SHOWN_MS, TimeUnit.MILLISECONDS)
    }

    /**
     * Show the block again as it is. If it has changed from [before] meanwhile, the player has been sent that already.
     */
    private fun stop(playerRef: PlayerRef, location: Location, before: Int, base: String) {
        val isStillHere = playerRef.reference?.takeIf { it.isValid }?.store?.externalData?.world === location.grid.world
        if (!isStillHere || blockAt(location) != before) return
        // Not the state it's in: closing again would play from fully open
        indexOf(base)?.let { show(playerRef, location, it) }
    }

    private fun blockAt(location: Location): Int? {
        val at = location.origin
        return location.grid.blocksAt(at)?.get(at.x, at.y, at.z)
    }

    private fun show(playerRef: PlayerRef, location: Location, block: Int) {
        val at = location.origin
        val rotation = location.grid.blocksAt(at)?.getRotationIndex(at.x, at.y, at.z) ?: return
        playerRef.packetHandler.write(
            ServerSetBlock(location.grid.networkId, at.x, at.y, at.z, block, 0, rotation.toByte()),
        )
        // Being sent a block clears its cracks
        val health = location.sectionRef.takeIf { it.isValid }
            ?.let { it.store.getComponent(it, BlockHealthSection.getComponentType()) }
            ?.getHealth(at.x, at.y, at.z) ?: return
        if (health < BlockHealth.FULL_HEALTH) {
            playerRef.packetHandler.write(
                UpdateBlockDamage(location.grid.networkId, BlockPosition(at.x, at.y, at.z), health, 0f),
            )
        }
    }
}
