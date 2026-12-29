package net.civhorizons.horizons.reinforcement.data

import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The block each player last hit, for as long as they might still be hitting it.
 *
 * The game doesn't say when a player stops, so it is taken from the time since their last hit.
 */
class RecentHits(private val now: () -> Long = System::nanoTime) {

    /**
     * @param world the name of the world the block is in
     * @param reinforcement as the hit left it, or null if the block isn't reinforced
     */
    data class Hit(val world: String, val reinforcement: BlockReinforcement?, val at: Long)

    private val hits = ConcurrentHashMap<UUID, Hit>()

    fun record(player: UUID, world: String, reinforcement: BlockReinforcement?) {
        // A copy, since later damage changes the original
        hits[player] = Hit(world, reinforcement?.copy(), now())
    }

    /**
     * What [player] is hitting in [world], or null once they have stopped.
     */
    fun current(player: UUID, world: String): Hit? {
        val hit = hits[player] ?: return null
        val isOver = hit.world != world || now() - hit.at >= LASTS_NANOS
        if (isOver) hits.remove(player, hit)
        return hit.takeUnless { isOver }
    }

    internal companion object {
        // Twice the slowest tool's swing, a shovel's 0.68 seconds, so it doesn't flicker between hits
        const val LASTS_NANOS = 1_500_000_000L
    }
}
