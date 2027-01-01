package net.civhorizons.horizons.reinforcement.model

import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.RolePermission
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.util.UUID

/**
 * Who may do what to a reinforced block
 *
 * A deleted group grants nothing
 */
object ReinforcementRules {

    private fun holds(group: Group?, player: UUID, permission: RolePermission): Boolean =
        group != null && !group.deleted && group.hasPermission(player, permission)

    fun canReinforce(group: Group?, player: UUID): Boolean = holds(group, player, ReinforcementPermission.REINFORCE)

    fun canAccess(group: Group?, player: UUID): Boolean = holds(group, player, ReinforcementPermission.ACCESS)

    fun canBypass(group: Group?, player: UUID, bypassEnabled: Boolean): Boolean =
        bypassEnabled && holds(group, player, ReinforcementPermission.BYPASS)

    /**
     * Break [damage] off the reinforcement. Damage is in full block breaks, just like Hytale's block damage.
     *
     * @return true if the reinforcement is broken through and should be removed
     */
    fun applyDamage(reinforcement: BlockReinforcement, damage: Float): Boolean {
        if (damage > 0f) reinforcement.health -= damage
        return reinforcement.health <= 0f
    }

    /**
     * The vanilla block damage to apply so the block's cracks show how much of the reinforcement is left.
     *
     * This moves it to the reinforcement's remaining fraction, 1 (intact) to 0 (broken).
     * Not below [MIN_VISIBLE_HEALTH], so the block won't break.
     *
     * @param currentHealth the block's vanilla health before this hit
     */
    fun crackDamage(currentHealth: Float, reinforcement: BlockReinforcement): Float {
        val fraction = if (reinforcement.maxHealth > 0f) reinforcement.health / reinforcement.maxHealth else 1f
        val target = fraction.coerceIn(MIN_VISIBLE_HEALTH, 1f)
        return (currentHealth - target).coerceAtLeast(0f)
    }

    // Leaves the block cracked to the brink without breaking it
    const val MIN_VISIBLE_HEALTH = 0.05f

    /**
     * Whether the reinforcement has lost no more than [maxDamage] of its strength, from 0 to 1
     */
    fun isRefundable(reinforcement: BlockReinforcement, maxDamage: Float): Boolean =
        reinforcement.maxHealth - reinforcement.health <= reinforcement.maxHealth * maxDamage

    /**
     * Whether a hit with [material] should replace an existing reinforcement
     */
    fun shouldReplace(existing: BlockReinforcement, material: String): Boolean =
        existing.material != material || existing.health < existing.maxHealth
}
