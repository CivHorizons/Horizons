package net.civhorizons.horizons.groups.event

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.groups.GroupsAPI
import net.civhorizons.horizons.util.onWorldThread

/**
 * Keeps the username stored on a player's group memberships current when they finish joining.
 */
class GroupUsernameRefreshListener(val groupsApi: GroupsAPI) {

    fun onPlayerReady(event: PlayerReadyEvent) = event.onWorldThread { groupsApi.refreshUsername(it) }
}
