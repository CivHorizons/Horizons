package net.civhorizons.horizons.reinforcement.connected

import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World

/**
 * Who is placing a block right now, on each world's thread. The game doesn't pass it on to the blocks around it that
 * change shape because of the placement.
 */
class Builders {

    private val placing = ThreadLocal<PlayerRef?>()

    /**
     * The player whose placement this thread is carrying out, or null if there is none.
     */
    val current: PlayerRef? get() = placing.get()

    /**
     * [player] is about to place a block in [world]. The blocks around it change in the same call, so they are
     * forgotten at the world's next task.
     */
    fun placing(world: World, player: PlayerRef) {
        placing.set(player)
        world.execute(placing::remove)
    }
}
