package net.civhorizons.horizons.menu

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
}
