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
    fun `the tab buttons switch between all the tabs`() = scenario {
        val player = puppet("Player")

        player.command("groups")
        player.expectPage("GroupsHomePage")

        player.clickTab("reinforcement")
        player.expectPage("ReinforcementPage")

        player.clickTab("surveillance")
        player.expectPage("SurveillanceTabPage")

        player.clickTab("aegis")
        player.expectPage("AegisTabPage")

        player.clickTab("tasks")
        player.expectPage("TasksPage")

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

    @Scenario
    fun `a status shown just as another tab is clicked stays on its own page`() = scenario {
        val player = puppet("Player")
        player.command("groups")
        player.expectPage("GroupsHomePage").click("#SidebarCreateButton")
        player.expectPage("GroupCreatePage")

        // An empty name is refused, which only changes the status line
        player.clickThenTab("#CreateButton", "", "aegis")
        player.expectSeesOpenPage()
    }

    @Scenario
    fun `a search made just as another tab is clicked stays on its own page`() = scenario {
        val player = puppet("Player")
        player.command("groups")
        player.expectPage("GroupsHomePage")
        player.clickTab("aegis")
        player.expectPage("AegisTabPage")

        player.clickThenTab("#SearchInput", "Keep", "groups")
        player.expectSeesOpenPage()
    }

    @Scenario
    fun `the surveillance list arriving after its tab is left changes nothing`() = scenario {
        val player = puppet("Player")

        player.openThenLeaveTab("surveillance", nextTabId = "groups")
        player.expectSeesOpenPage()

        player.openThenLeaveTab("surveillance", nextTabId = null)
        player.expectSeesOpenPage()
    }
}
