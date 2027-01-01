package net.civhorizons.horizons.groups.listener

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.util.onWorldThread

/**
 * Keeps the username stored on a player's group memberships current when they finish joining.
 */
class GroupUsernameRefreshListener(val groupsService: GroupsService) {

    fun onPlayerReady(event: PlayerReadyEvent) = event.onWorldThread { groupsService.refreshUsername(it) }
}
