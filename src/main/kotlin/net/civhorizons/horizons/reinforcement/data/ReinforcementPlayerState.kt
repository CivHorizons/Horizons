package net.civhorizons.horizons.reinforcement.data

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * What each online player is doing with reinforcements. Kept in memory only and forgotten when they leave.
 */
class ReinforcementPlayerState {

    enum class Mode {
        // Normal play
        NONE,

        // Every block placed is reinforced with [State.fortifyMaterial]
        FORTIFY,

        // Hitting a block while holding a material reinforces it
        REINFORCE,

        // Hitting a block shows its reinforcement
        INFO,
    }

    /**
     * @param group the group new reinforcements go to
     * @param fortifyMaterial the item fortify mode uses
     * @param bypass whether the player breaks their own groups' blocks as if they weren't reinforced
     */
    data class State(
        val mode: Mode = Mode.NONE,
        val group: UUID? = null,
        val fortifyMaterial: String? = null,
        val bypass: Boolean = true,
    )

    private val states = ConcurrentHashMap<UUID, State>()

    operator fun get(player: UUID): State = states[player] ?: State()

    fun update(player: UUID, change: (State) -> State): State =
        states.compute(player) { _, old -> change(old ?: State()) }!!

    fun forget(player: UUID) {
        states.remove(player)
    }
}
