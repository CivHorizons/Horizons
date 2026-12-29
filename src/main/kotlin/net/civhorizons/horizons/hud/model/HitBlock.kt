package net.civhorizons.horizons.hud.model

/**
 * The block a player is hitting, as their HUD shows it.
 *
 * @param reinforcement null if it isn't reinforced
 */
data class HitBlock(val reinforcement: Reinforcement?) {
    /**
     * @param group the path of the group it is reinforced to, or null if the player isn't in it
     * @param material the item it was reinforced with
     */
    data class Reinforcement(val group: String?, val material: String, val strength: Float, val maxStrength: Float)
}
