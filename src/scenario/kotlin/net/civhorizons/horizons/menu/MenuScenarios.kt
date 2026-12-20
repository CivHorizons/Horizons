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
    fun `the tab buttons switch between Groups, Reinforcement and Surveillance`() = scenario {
        val player = puppet("Player")

        player.command("groups")
        player.expectPage("GroupsHomePage")

        player.clickTab("reinforcement")
        player.expectPage("ReinforcementPage")

        player.clickTab("surveillance")
        player.expectPage("SurveillanceTabPage")

        player.clickTab("groups")
        player.expectPage("GroupsHomePage")
    }
}
