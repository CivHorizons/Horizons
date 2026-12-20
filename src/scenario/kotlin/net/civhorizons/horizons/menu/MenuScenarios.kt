package net.civhorizons.horizons.menu

import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * The Horizons menu and its tabs.
 */
class MenuScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("the tab buttons switch between Groups, Reinforcement and Surveillance") {
            val player = puppet("Player")

            command(player, "groups")
            expectPage(player, "GroupsHomePage")

            clickTab(player, "reinforcement")
            expectPage(player, "ReinforcementPage")

            clickTab(player, "surveillance")
            expectPage(player, "SurveillanceTabPage")

            clickTab(player, "groups")
            expectPage(player, "GroupsHomePage")
        },
    )
}
