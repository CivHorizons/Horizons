package net.civhorizons.horizons.hud.model

import net.civhorizons.horizons.aegis.model.ShownField
import net.civhorizons.horizons.reinforcement.data.ReinforcementPlayerState.Mode

/**
 * A player's current state, as their HUD shows it.
 *
 * @param reinforcing null in normal play
 * @param field the Aegis field they are in, or null outside any they are told of
 * @param chatGroup the path of the group their chat goes to, or null if it's local
 */
data class HudStatus(
    val reinforcing: Reinforcing? = null,
    val chatGroup: String? = null,
    val isBypassOff: Boolean = false,
    val field: ShownField? = null,
) {
    /**
     * @param group the path of the group they reinforce to, or null if they can't reinforce to one
     * @param material the item that would be used, or null if there isn't one
     * @param count how many of [material] they carry
     */
    data class Reinforcing(
        val mode: Mode,
        val group: String? = null,
        val material: String? = null,
        val count: Int = 0,
    )
}
