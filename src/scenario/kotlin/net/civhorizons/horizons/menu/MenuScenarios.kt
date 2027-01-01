package net.civhorizons.horizons.menu

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.hud.ui.CornerHud
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.tasks.TasksModule
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import kotlin.time.Duration.Companion.milliseconds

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
    fun `a player who joins is welcomed until they open the menu, and again when they rejoin`() = scenario {
        val player = puppet("Player")
        player.expectHud(CornerHud.KEY).expectShown("#Welcome")

        player.pressMenuKey()
        player.expectPage("GroupsHomePage")
        player.expectHud(CornerHud.KEY).expectShown("#Welcome", shown = false)
        player.closePage()
        pause(HUD_RETURNS)
        player.expectHud(CornerHud.KEY).expectShown("#Welcome", shown = false)

        player.rejoin()
        player.expectHud(CornerHud.KEY).expectShown("#Welcome")
        player.command("tasks")
        player.expectHud(CornerHud.KEY).expectShown("#Welcome", shown = false)
    }

    @Scenario
    fun `the Tasks tab glows until Getting Started is finished, and then the welcome stops too`() = scenario {
        val player = puppet("Player")
        player.command("groups")
        player.expectPage("GroupsHomePage")
        expectGlow(player)
        player.clickTab("tasks")
        player.expectPage("TasksPage")
        expectGlow(player, glows = false)
        player.clickTab("aegis")
        player.expectPage("AegisTabPage")
        expectGlow(player)

        action("${player.name} finishes Getting Started") {
            val tasks = Horizons.instance.tasksModule.service
            tasks.lists.single { it.id == GettingStarted.ID }.tasks.forEach { tasks.complete(player.uuid, it.id) }
        }
        player.clickTab("groups")
        player.expectPage("GroupsHomePage")
        expectGlow(player, glows = false)

        player.closePage()
        player.rejoin()
        pause(HUD_RETURNS)
        player.expectNoHud(CornerHud.KEY)
    }

    private fun HorizonsScenarioContext.expectGlow(player: Actor, glows: Boolean = true) {
        val tab = Horizons.instance.menuModule.tabs.indexOfFirst { it.id == TasksModule.MENU_TAB }
        expect("the Tasks tab ${if (glows) "glows" else "doesn't glow"}") {
            val style = player.page.value("#MenuTabs[$tab].Style")
            if ((style != null) != glows) fail("Its style is $style")
        }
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

    private companion object {
        val HUD_RETURNS = 300.milliseconds
    }
}
