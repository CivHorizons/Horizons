package net.civhorizons.horizons.menu

import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Horizons menu and its tabs.
 */
@Scenarios
class MenuScenarios : ScenarioSuite {

    @Scenario
    fun `the tab buttons switch between Groups, Reinforcement, Surveillance and Aegis`() = scenario {
        val player = puppet("Player")

        player.command("groups")
        player.expectPage("GroupsHomePage")

        player.clickTab("reinforcement")
        player.expectPage("ReinforcementPage")

        player.clickTab("surveillance")
        player.expectPage("SurveillanceTabPage")

        player.clickTab("aegis")
        player.expectPage("AegisTabPage")

        player.clickTab("groups")
        player.expectPage("GroupsHomePage")
    }

    @Scenario
    fun `the menu key opens the menu on Groups, and closes it again`() = scenario {
        val player = puppet("Player")

        player.pressMenuKey()
        player.expectPage("GroupsHomePage")

        player.pressMenuKey()
        eventually("the menu closes", explain = { "Still open: ${player.page.key}" }) { !player.page.isOpen }
    }
}
