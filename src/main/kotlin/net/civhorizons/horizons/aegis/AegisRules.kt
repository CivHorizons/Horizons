package net.civhorizons.horizons.aegis

import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import net.civhorizons.horizons.reinforcement.component.BlockPos
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The rules of Aegis fields, free of game state.
 */
object AegisRules {

    /**
     * True if [x], [y], [z] is inside the field of [type] around [center].
     */
    fun contains(center: BlockPos, type: AegisType, x: Int, y: Int, z: Int): Boolean {
        if (abs(x - center.x) > type.radius || abs(z - center.z) > type.radius) return false
        val dy = y - center.y
        return (type.below == AegisConfig.UNLIMITED || dy >= -type.below) &&
            (type.above == AegisConfig.UNLIMITED || dy <= type.above)
    }

    /**
     * The field's strength, capped at what its type allows now, in case the config lowered it.
     */
    fun strength(aegis: Aegis, type: AegisType): Float = aegis.strength.coerceIn(0f, type.strength)

    /**
     * True if the field works: its group still exists and it has strength left.
     */
    fun isUp(aegis: Aegis, type: AegisType, group: Group?): Boolean =
        group != null && !group.deleted && strength(aegis, type) > 0f

    /**
     * True if a field of [group] and [type] that is up stops [player] doing [action]. Members are never stopped.
     */
    fun stops(type: AegisType, group: Group, player: UUID, action: AegisAction): Boolean =
        action in type.stops && !group.isMember(player)

    /**
     * Take what stopping [action] costs from [aegis]'s strength. True if that brought the field down.
     */
    fun wear(aegis: Aegis, type: AegisType, action: AegisAction): Boolean {
        val cost = type.stops[action] ?: return false
        val before = strength(aegis, type)
        aegis.strength = (before - cost).coerceAtLeast(0f)
        return before > 0f && aegis.strength <= 0f
    }

    /**
     * How many repair items it takes to restore [aegis] to full strength, or null if its type can't be repaired.
     */
    fun repairCost(aegis: Aegis, type: AegisType): Int? {
        if (type.repairItem == null || type.repairStrength <= 0f) return null
        val missing = type.strength - strength(aegis, type)
        return ceil(missing / type.repairStrength).toInt().coerceAtLeast(0)
    }

    /**
     * Restore [items] repair items' worth of strength to [aegis], up to full.
     */
    fun repair(aegis: Aegis, type: AegisType, items: Int) {
        aegis.strength = (strength(aegis, type) + items * type.repairStrength).coerceAtMost(type.strength)
    }

    fun canManage(group: Group?, player: UUID): Boolean =
        group != null && !group.deleted && group.hasPermission(player, Permission.MANAGE_AEGIS)
}
