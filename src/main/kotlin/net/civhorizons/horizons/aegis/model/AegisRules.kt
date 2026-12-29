package net.civhorizons.horizons.aegis.model

import net.civhorizons.horizons.aegis.AegisConfig
import net.civhorizons.horizons.aegis.AegisConfig.AegisType
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.util.BlockPos
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The rules of Aegis fields, free of game state.
 */
@Suppress("TooManyFunctions")
object AegisRules {

    private const val HOUR_MILLIS = 3_600_000f
    private const val SECOND_MILLIS = 1_000f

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
     * The field's strength at [now]: its [maxStrength] less its damage. A worn young field keeps growing, with the
     * damage still taken off, until it is down.
     */
    fun strength(aegis: Aegis, type: AegisType, now: Long): Float =
        (maxStrength(aegis, type, now) - aegis.damage).coerceAtLeast(0f)

    /**
     * True if the field works at [now]: its group still exists and it has strength left.
     */
    fun isUp(aegis: Aegis, type: AegisType, group: Group?, now: Long): Boolean =
        group != null && !group.deleted && strength(aegis, type, now) > 0f

    /**
     * True if a field of [group] and [type] that is up stops [player] doing [action]. Members are never stopped. Null
     * for [player] is something no player is known to have caused, which counts as a stranger's.
     */
    fun stops(type: AegisType, group: Group, player: UUID?, action: AegisAction): Boolean =
        action in type.stops && (player == null || !group.isMember(player))

    /**
     * True if [player] is told when they are in a field of [kind] and [group]. Others never learn of a Vault, since it
     * would give away what it hides.
     */
    fun isShownTo(kind: AegisKind, group: Group, player: UUID): Boolean =
        kind != AegisKind.VAULT || group.isMember(player)

    /**
     * Take what stopping [action] costs from [aegis]'s strength at [now]. True if that brought the field down.
     *
     * A field brought down takes its type's full strength as damage, so it stays down as it matures, until repaired.
     */
    fun wear(aegis: Aegis, type: AegisType, action: AegisAction, now: Long): Boolean {
        val cost = type.stops[action] ?: return false
        val before = strength(aegis, type, now)
        val wentDown = before > 0f && before <= cost
        if (wentDown) {
            aegis.damage = maxOf(aegis.damage, type.strength)
        } else if (before > 0f) {
            aegis.damage += cost
        }
        if (before > 0f) aegis.lastWornAt = now
        return wentDown
    }

    /**
     * True if [aegis] took wear too recently to take more at [now]. It still stops attempts.
     */
    fun coolingDown(aegis: Aegis, type: AegisType, now: Long): Boolean =
        aegis.lastWornAt > 0L && now - aegis.lastWornAt < type.wearCooldownSeconds * SECOND_MILLIS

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
        val repaired = (strength(aegis, type, now) + items * type.repairStrength).coerceAtMost(max)
        aegis.damage = max - repaired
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
        group != null && !group.deleted && group.hasPermission(player, AegisPermission.MANAGE_AEGIS)
}
