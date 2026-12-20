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
@Suppress("TooManyFunctions")
object AegisRules {

    private const val HOUR_MILLIS = 3_600_000f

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
     * The share of full strength [aegis] can have at [now], from its type's [AegisType.maturityStart] when new up to
     * 1 once [AegisType.maturityHours] have passed.
     */
    fun maturity(aegis: Aegis, type: AegisType, now: Long): Float {
        if (type.maturityHours <= 0f) return 1f
        val start = type.maturityStart.coerceIn(0f, 1f)
        val grown = ((now - aegis.createdAt) / (type.maturityHours * HOUR_MILLIS)).coerceIn(0f, 1f)
        return start + (1f - start) * grown
    }

    /**
     * The most strength [aegis] can have at [now]: its type's full strength, scaled by its [maturity].
     */
    fun maxStrength(aegis: Aegis, type: AegisType, now: Long): Float = type.strength * maturity(aegis, type, now)

    /**
     * The field's strength at [now]: what it has left, capped at its [maxStrength]. A young field grows as the cap
     * rises, unless it was worn below it.
     */
    fun strength(aegis: Aegis, type: AegisType, now: Long): Float =
        aegis.strength.coerceIn(0f, maxStrength(aegis, type, now))

    /**
     * True if the field works at [now]: its group still exists and it has strength left.
     */
    fun isUp(aegis: Aegis, type: AegisType, group: Group?, now: Long): Boolean =
        group != null && !group.deleted && strength(aegis, type, now) > 0f

    /**
     * True if a field of [group] and [type] that is up stops [player] doing [action]. Members are never stopped.
     */
    fun stops(type: AegisType, group: Group, player: UUID, action: AegisAction): Boolean =
        action in type.stops && !group.isMember(player)

    /**
     * Take what stopping [action] costs from [aegis]'s strength at [now]. True if that brought the field down.
     *
     * Wear comes off the strength the field has at [now], so a young field keeps it as it matures.
     */
    fun wear(aegis: Aegis, type: AegisType, action: AegisAction, now: Long): Boolean {
        val cost = type.stops[action] ?: return false
        val before = strength(aegis, type, now)
        aegis.strength = (before - cost).coerceAtLeast(0f)
        return before > 0f && aegis.strength <= 0f
    }

    /**
     * How many repair items it takes to restore [aegis] to its [maxStrength] at [now], or null if its type can't be
     * repaired.
     */
    fun repairCost(aegis: Aegis, type: AegisType, now: Long): Int? {
        if (type.repairItem == null || type.repairStrength <= 0f) return null
        val missing = maxStrength(aegis, type, now) - strength(aegis, type, now)
        return ceil(missing / type.repairStrength).toInt().coerceAtLeast(0)
    }

    /**
     * Restore [items] repair items' worth of strength to [aegis], up to its [maxStrength] at [now].
     */
    fun repair(aegis: Aegis, type: AegisType, items: Int, now: Long) {
        val max = maxStrength(aegis, type, now)
        aegis.strength = (strength(aegis, type, now) + items * type.repairStrength).coerceAtMost(max)
    }

    /**
     * How an Aegis is doing, for players.
     */
    enum class State {
        // Up at full strength, or worn but still up
        UP,

        // Up, and still growing to full strength
        MATURING,

        // Worn to nothing, until repaired
        DOWN,
    }

    fun state(aegis: Aegis, type: AegisType, now: Long): State = when {
        strength(aegis, type, now) <= 0f -> State.DOWN
        maturity(aegis, type, now) < 1f -> State.MATURING
        else -> State.UP
    }

    /**
     * When [aegis] reaches full strength, in epoch milliseconds. In the past once it has.
     */
    fun maturesAt(aegis: Aegis, type: AegisType): Long =
        aegis.createdAt + (type.maturityHours.coerceAtLeast(0f) * HOUR_MILLIS).toLong()

    fun canManage(group: Group?, player: UUID): Boolean =
        group != null && !group.deleted && group.hasPermission(player, Permission.MANAGE_AEGIS)
}
