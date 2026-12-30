package net.civhorizons.horizons.menu

import com.hypixel.hytale.server.core.HytaleServer
import com.hypixel.hytale.server.core.entity.entities.Player
import com.hypixel.hytale.server.core.event.events.player.PlayerInputActionEvent
import net.civhorizons.horizons.Horizons
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.ScenarioContext
import kotlin.time.Duration.Companion.milliseconds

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

    /**
     * Click [first] and then the tab [tabId] so quickly that the server handles both in the same tick.
     *
     * @param value what [first] captures, such as the text of a field
     */
    fun Actor.clickThenTab(first: String, value: String, tabId: String) {
        val tab = page.selectorFor("\"$tabId\"", "#MenuTabs[")
        action("$name clicks $first and the $tabId tab in the same tick") {
            // Both clicks wait in the world's queue until this lets go of its thread
            onWorld {
                check(puppet.click(first, value) && puppet.click(tab)) { "$name's page doesn't bind both" }
                Thread.sleep(CLICKS_ARRIVE.inWholeMilliseconds)
            }
        }
    }

    /**
     * Open the menu tab [tabId] and leave it in the same tick, for the tab [nextTabId] or, if null, no page at all.
     */
    fun Actor.openThenLeaveTab(tabId: String, nextTabId: String?) =
        action("$name opens the $tabId tab and leaves it for ${nextTabId ?: "the game"} in the same tick") {
            onWorld {
                val ref = checkNotNull(playerRef.reference)
                val menu = Horizons.instance.menuModule
                menu.open(ref, ref.store, playerRef, tabId)
                if (nextTabId != null) menu.open(ref, ref.store, playerRef, nextTabId)
                else menu.toggle(ref, ref.store, playerRef)
            }
        }

    /**
     * Expect the page the player sees to be the one the server has open for them, once any late update has arrived.
     */
    fun Actor.expectSeesOpenPage() {
        pause(LATE_UPDATES)
        expect("$name sees the page the server has open") {
            val open = onWorld {
                val ref = checkNotNull(playerRef.reference)
                ref.store.getComponent(ref, Player.getComponentType())?.pageManager?.customPage?.javaClass?.simpleName
            }
            val seen = page.key?.substringAfterLast('.')
            if (seen != open) fail("It sees $seen but the server has $open open")
        }
    }

    private companion object {
        val CLICKS_ARRIVE = 100.milliseconds
        val LATE_UPDATES = 500.milliseconds
    }
}
