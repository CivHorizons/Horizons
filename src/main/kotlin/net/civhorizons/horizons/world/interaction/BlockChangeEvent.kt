package net.civhorizons.horizons.world.interaction

import com.hypixel.hytale.component.system.CancellableEcsEvent
import com.hypixel.hytale.server.core.Message
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid
import org.joml.Vector3i

/**
 * Someone is about to change the block at [targetBlock], or what is in its space, in a way the game has no event for.
 * Goes to the entity behind it, which isn't always a player, before anything has changed.
 */
class BlockChangeEvent(
    val chunkGrid: ChunkGrid,
    val targetBlock: Vector3i,
    val cause: Cause,
) : CancellableEcsEvent() {

    enum class Cause {
        // Turned into another block, or another state of its own, like soil that is tilled
        TRANSFORM,

        // Filled up with more of the same, like a half block with a second one
        FILL,

        // Picked up whole, to be carried
        CARRY,

        // A fluid poured into its space
        POUR,

        // The fluid in its space taken away
        SCOOP,

        // Baited, harvested or given an animal, which is only using it
        TEND,
    }

    /**
     * What to tell the player when this is cancelled, if anything.
     */
    var refusal: Message? = null
        private set

    /**
     * Cancel the change because of [reason].
     */
    fun refuse(reason: Message) {
        isCancelled = true
        refusal = reason
    }
}
