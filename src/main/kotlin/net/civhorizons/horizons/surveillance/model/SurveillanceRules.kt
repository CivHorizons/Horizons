package net.civhorizons.horizons.surveillance.model

import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.RolePermission
import net.civhorizons.horizons.surveillance.SurveillanceConfig
import net.civhorizons.horizons.util.BlockPos
import java.util.UUID
import kotlin.math.abs

/**
 * The rules of Sentries and Sentinels, free of game state.
 */
// One place for every rule, so they can be read and tested together
@Suppress("TooManyFunctions")
object SurveillanceRules {

    private const val SECOND_MS = 1000L
    private const val MINUTE_MS = 60 * SECOND_MS
    private const val DAY_MS = 24 * 60 * MINUTE_MS

    /**
     * How a block is doing, by how long since a member of its group was in range.
     */
    enum class State {
        // Alerts and logs
        ACTIVE,

        // No alerts, but a Sentinel still logs
        DORMANT,

        // Neither, and the log is wiped. A member coming back wakes it.
        DEACTIVATED,

        // Its group is deleted
        ORPHANED,
    }

    /**
     * True if [x], [y], [z] is inside the cube of [radius] around [block].
     */
    fun contains(block: BlockPos, radius: Int, x: Int, y: Int, z: Int): Boolean =
        abs(x - block.x) <= radius && abs(y - block.y) <= radius && abs(z - block.z) <= radius

    fun state(block: SurveillanceBlock, group: Group?, now: Long, config: SurveillanceConfig): State {
        if (group == null || group.deleted) return State.ORPHANED
        val away = now - block.lastMemberVisit
        val dormantAfter = config.dormantAfterDays * DAY_MS
        return when {
            away < dormantAfter -> State.ACTIVE
            away < dormantAfter + config.deactivateAfterDays * DAY_MS -> State.DORMANT
            else -> State.DEACTIVATED
        }
    }

    fun alerts(state: State): Boolean = state == State.ACTIVE

    fun logs(kind: SurveillanceKind, state: State): Boolean =
        kind == SurveillanceKind.SENTINEL && (state == State.ACTIVE || state == State.DORMANT)

    /**
     * True if what [player] does near a block of [group] is alerted and logged: they aren't a member.
     */
    fun watches(group: Group, player: UUID): Boolean = !group.isMember(player)

    /**
     * True if [player] may be alerted about a block of [group]: they hold Receive Alerts and haven't muted the group.
     */
    fun hearsAlerts(group: Group, player: UUID, muted: Boolean): Boolean =
        canReceiveAlerts(group, player) && !muted

    fun canReceiveAlerts(group: Group?, player: UUID): Boolean =
        holds(group, player, SurveillancePermission.RECEIVE_ALERTS)

    fun canReadLogs(group: Group?, player: UUID): Boolean = holds(group, player, SurveillancePermission.READ_LOGS)

    fun canManage(group: Group?, player: UUID): Boolean =
        holds(group, player, SurveillancePermission.MANAGE_SURVEILLANCE)

    /**
     * True if the block's page opens for [player]: they can read its log or manage it.
     */
    fun canOpen(group: Group?, player: UUID): Boolean = canReadLogs(group, player) || canManage(group, player)

    /**
     * True if enough time has passed since [lastAlert], in epoch milliseconds, to alert again.
     */
    fun cooldownAllows(lastAlert: Long?, now: Long, cooldownSeconds: Int): Boolean =
        lastAlert == null || now - lastAlert >= cooldownSeconds * SECOND_MS

    /**
     * True if a member visit at [now] should be saved, rather than only kept in memory.
     */
    fun shouldSaveVisit(block: SurveillanceBlock, now: Long, persistMinutes: Int): Boolean =
        now - block.lastSavedVisit >= persistMinutes * MINUTE_MS

    /**
     * The name a block gets when activated.
     */
    fun defaultName(kind: SurveillanceKind, pos: BlockPos): String =
        "${kind.name.lowercase().replaceFirstChar { it.uppercase() }} ${pos.x}, ${pos.y}, ${pos.z}"

    private fun holds(group: Group?, player: UUID, permission: RolePermission) =
        group != null && !group.deleted && group.hasPermission(player, permission)
}
