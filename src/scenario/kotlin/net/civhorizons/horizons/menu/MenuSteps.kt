package net.civhorizons.horizons.menu

import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.ScenarioContext

/**
 * Scenario steps for the Horizons menu.
 */
interface MenuSteps : ScenarioContext {

    /**
     * Click the menu tab [tabId], such as `groups`, on the open menu page.
     */
    fun Actor.clickTab(tabId: String) {
        val tab = page.selectorFor("\"$tabId\"", "#MenuTabs[")
        click(tab)
    }

    /**
     * Press the key that opens the menu. Puppets have no keys, so this fires the event the server makes of the press.
     */
    fun Actor.pressMenuKey() = action("$name presses the menu key") {
        onWorld {
            val ref = checkNotNull(playerRef.reference)
            val player = checkNotNull(ref.store.getComponent(ref, Player.getComponentType()))
            HytaleServer.get().eventBus
                .dispatchFor(PlayerInputActionEvent.Started::class.java, MenuModule.OPEN_KEY)
                .dispatch(PlayerInputActionEvent.Started(ref, player, playerRef, MenuModule.OPEN_KEY))
        }
    }
}
