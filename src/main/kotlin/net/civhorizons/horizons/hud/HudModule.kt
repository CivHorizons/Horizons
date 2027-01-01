package net.civhorizons.horizons.hud

import com.hypixel.hytale.server.core.event.events.player.PlayerReadyEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsModule
import net.civhorizons.horizons.hud.listener.StatusHudListener
import net.civhorizons.horizons.hud.system.CornerHudSystem
import net.civhorizons.horizons.hud.system.HitBlockHudSystem
import net.civhorizons.horizons.hud.system.StatusHudSystem

/**
 * What Horizons keeps on a player's screen while they play.
 */
class HudModule(horizons: Horizons) : HorizonsModule(horizons) {

    override fun setup() {
        val listener = StatusHudListener()
        horizons.eventRegistry.registerGlobal(PlayerReadyEvent::class.java) { listener.onPlayerReady(it) }
        horizons.entityStoreRegistry.registerSystem(
            StatusHudSystem(
                horizons.reinforcementModule.service,
                horizons.chatModule.service,
                horizons.aegisModule.service,
            ),
        )
        horizons.entityStoreRegistry.registerSystem(
            CornerHudSystem(horizons.menuModule.prompts, horizons.tasksModule.service),
        )
        horizons.entityStoreRegistry.registerSystem(HitBlockHudSystem(horizons.reinforcementModule.service))
    }
}
