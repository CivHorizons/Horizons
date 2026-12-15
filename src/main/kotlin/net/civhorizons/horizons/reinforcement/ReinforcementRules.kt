package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.groups.resource.GroupComponent
import net.civhorizons.horizons.groups.resource.GroupComponent.GroupRole.Permission
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.util.UUID

/**
 * Who may do what to a reinforced block
 *
 * A deleted group grants nothing
 */
object ReinforcementRules {

    private fun holds(group: GroupComponent?, player: UUID, permission: Permission): Boolean =
        group != null && !group.deleted && group.hasPermission(player, permission)

    fun canReinforce(group: GroupComponent?, player: UUID): Boolean = holds(group, player, Permission.REINFORCE)

    fun canAccess(group: GroupComponent?, player: UUID): Boolean = holds(group, player, Permission.ACCESS)

    fun canBypass(group: GroupComponent?, player: UUID, bypassEnabled: Boolean): Boolean =
        bypassEnabled && holds(group, player, Permission.BYPASS)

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
     * Whether a hit with [material] should replace an existing reinforcement
     */
    fun shouldReplace(existing: BlockReinforcement, material: String): Boolean =
        existing.material != material || existing.health < existing.maxHealth
}
