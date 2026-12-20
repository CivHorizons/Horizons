package net.civhorizons.horizons.menu

import net.civhorizons.puppet.player.Puppet
import net.civhorizons.puppet.scenario.ScenarioContext

/**
 * Scenario steps for the Horizons menu.
 */
interface MenuSteps : ScenarioContext {

    /**
     * [puppet] clicks the menu tab [tabId], such as `groups`, on its open menu page.
     */
    fun clickTab(puppet: Puppet, tabId: String) {
        val page = puppet.page ?: fail("${puppet.name} has no page open")
        val tab = page.boundTo("\"$tabId\"").firstOrNull { it.startsWith("#MenuTabs[") }
            ?: fail("${page.key} has no $tabId tab. Bound: ${page.bindings.keys}")
        click(puppet, tab)
    }
}
