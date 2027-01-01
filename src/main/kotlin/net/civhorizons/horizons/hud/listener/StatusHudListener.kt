package net.civhorizons.horizons.hud.listener

import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.hud.ui.StatusHud
import net.civhorizons.horizons.util.onWorldThread

/**
 * Gives a player their HUD when they join, and again in each world they enter, in case their game dropped it.
 */
class StatusHudListener {

    fun onPlayerReady(event: PlayerReadyEvent) {
        val ref = event.playerRef
        event.onWorldThread { playerRef ->
            ref.store.getComponent(ref, Player.getComponentType())
                ?.hudManager?.addCustomHud(playerRef, StatusHud(playerRef, ref.store.externalData.world.name))
        }
    }
}
