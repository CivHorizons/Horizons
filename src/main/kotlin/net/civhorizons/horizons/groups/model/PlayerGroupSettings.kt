package net.civhorizons.horizons.groups.model

import java.util.UUID

/**
 * A player's own settings for one of their groups.
 *
 * @param alertsMuted they hear no alerts from the group's Sentries and Sentinels. Its subgroups' are muted separately.
 * @param hiddenOnMap they aren't shown on the map to the members of the group and its subgroups
 */
data class PlayerGroupSettings(
    val alertsMuted: Boolean = false,
    val hiddenOnMap: Boolean = false,
) {
    /**
     * Whose settings they are, and for which group.
     */
    data class Key(val player: UUID, val group: UUID)
}
