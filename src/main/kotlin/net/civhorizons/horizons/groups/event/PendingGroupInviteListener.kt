package net.civhorizons.horizons.groups.event

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.groups.GroupsAPI
import net.civhorizons.horizons.groups.ui.groupsTranslation
import net.civhorizons.horizons.util.onWorldThread

/**
 * Tells a player about their pending group invites when they finish joining.
 */
class PendingGroupInviteListener(val groupsApi: GroupsAPI) {

    fun onPlayerReady(event: PlayerReadyEvent) = event.onWorldThread { playerRef ->
        val invites = groupsApi.getInvitesFor(playerRef)
        if (invites.isNotEmpty()) {
            playerRef.sendMessage(groupsTranslation("invite.pending").param("count", invites.size))
        }
    }
}
