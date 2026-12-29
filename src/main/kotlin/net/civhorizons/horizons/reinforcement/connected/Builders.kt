package net.civhorizons.horizons.reinforcement.connected

import com.hypixel.hytale.server.core.universe.PlayerRef
import com.hypixel.hytale.server.core.universe.world.World

/**
 * Who is placing or breaking a block right now, on each world's thread. The game doesn't pass it on to the blocks
 * around it that change shape because of that.
 */
class Builders {

    private val building = ThreadLocal<PlayerRef?>()

    /**
     * The player whose block this thread is placing or breaking, or null if there is none.
     */
    val current: PlayerRef? get() = building.get()

    /**
     * [player] is about to place or break a block in [world]. The blocks around it change in the same call, so they are
     * forgotten at the world's next task.
     */
    fun startBuilding(world: World, player: PlayerRef) {
        building.set(player)
        world.execute(building::remove)
    }
}
