package net.civhorizons.horizons.groups.listener

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.groups.GroupsService
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.util.notify
import net.civhorizons.horizons.util.onWorldThread

/**
 * Tells a player about their pending group invites when they finish joining.
 */
class PendingGroupInviteListener(val groupsService: GroupsService) {

    fun onPlayerReady(event: PlayerReadyEvent) = event.onWorldThread { playerRef ->
        val invites = groupsService.getInvitesFor(playerRef)
        if (invites.isNotEmpty()) {
            playerRef.notify(groupsTranslation("invite.pending").param("count", invites.size))
        }
    }
}
