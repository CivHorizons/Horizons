package net.civhorizons.horizons.groups

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Message keys, texts and timings the group scenarios use.
 */
internal object GroupScenarioValues {
    const val INVITE_RECEIVED = "horizons-groups.invite.received"
    const val INVITE_PENDING = "horizons-groups.invite.pending"
    val INVITE_WAIT = 5.seconds
    val PAGE_SETTLE = 500.milliseconds

    const val LAST_OWNER =
        "You're the only Owner of this group. Make someone else an Owner first, or delete the group."

    /**
     * What the menu says to a player who can't create a group because they own [limit] of them.
     */
    fun tooManyGroups(limit: Int) =
        "You can't create another group while you own $limit or more. Subgroups don't count."
}
