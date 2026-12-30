package net.civhorizons.horizons.moderation.model

import java.util.UUID

/**
 * How much a member of staff may do with bans and warnings.
 */
enum class StaffRank {
    MODERATOR,
    ADMIN;

    /**
     * Whether they may penalize someone of rank [other], or a player who isn't staff if null.
     */
    fun mayPenalize(other: StaffRank?): Boolean = this == ADMIN || other == null

    /**
     * @param offense the standard offense it's for, or null for a custom penalty
     * @param penalty null if it isn't picked yet
     */
    fun mayGive(offense: Offense?, penalty: Penalty?): Boolean =
        this == ADMIN || (offense != null && penalty != Penalty.PermanentBan)

    /**
     * Whether [staff], who has this rank, may lift [ban]. A moderator's own ban doesn't count as theirs while a ban it
     * replaced would still be running if that was someone else's: lifting it would end that one too.
     *
     * @param record the record [ban] is on
     */
    fun mayLift(ban: Ban, record: PlayerRecord, staff: UUID, now: Long): Boolean =
        this == ADMIN || isOnlyBy(staff, ban, record, now)

    /**
     * Whether [staff], who has this rank, could lift a new ban of theirs that replaces [replaced].
     *
     * @param record the record the replaced bans are on
     */
    fun mayLiftAfterReplacing(replaced: List<Ban>, record: PlayerRecord, staff: UUID, now: Long): Boolean =
        replaced.all { mayLift(it, record, staff, now) }

    private fun isOnlyBy(staff: UUID, ban: Ban, record: PlayerRecord, now: Long): Boolean =
        ban.issuer == staff && record.replacedWhenGiven(ban)
            .filterNot { it.expiresAt != null && it.expiresAt <= now }
            // Always going back in time, so this can't go round in circles
            .all { it.createdAt < ban.createdAt && isOnlyBy(staff, it, record, now) }
}
