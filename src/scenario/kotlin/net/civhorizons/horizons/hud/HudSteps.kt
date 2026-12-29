package net.civhorizons.horizons.hud

import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.universe.world.World
import net.civhorizons.horizons.hud.model.HudStatus
import net.civhorizons.horizons.hud.ui.StatusHud
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.ScenarioContext

/**
 * Scenario steps for the HUD.
 */
interface HudSteps : ScenarioContext {

    /**
     * Expect the puppet to have been shown a HUD in [on], the scenario's own world by default, with exactly [status].
     */
    fun Actor.expectHud(status: HudStatus, on: World = world) {
        var found: StatusHud? = null
        eventually("$name's HUD shows $status", explain = { "It shows ${found?.status} in ${found?.world}" }) {
            found = puppet.onWorld { ref, store ->
                val player = checkNotNull(store.getComponent(ref, Player.getComponentType()))
                player.hudManager.getCustomHud(StatusHud.KEY) as? StatusHud
            }.await()
            found?.status == status && found?.world == on.name
        }
    }
}
