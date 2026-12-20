package net.civhorizons.horizons.groups

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Message keys and timings the group scenarios use.
 */
internal object GroupScenarioValues {
    const val INVITE_RECEIVED = "horizons-groups.invite.received"
    const val INVITE_PENDING = "horizons-groups.invite.pending"
    val INVITE_WAIT = 5.seconds
    val PAGE_SETTLE = 500.milliseconds
}
