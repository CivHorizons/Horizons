package net.civhorizons.horizons.tasks

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.hud.ui.CornerHud
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks
import net.civhorizons.puppet.scenario.PageView
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * The Tasks tab, and what players are told when they do a task.
 */
@Scenarios
class TasksPageScenarios : ScenarioSuite {

    private val service get() = Horizons.instance.tasksModule.service
    private val list get() = service.lists.single { it.id == GettingStarted.ID }

    @Scenario
    fun `a new player finds every task on the tab, none of them ticked`() = scenario {
        val player = puppet("Player")

        player.command("tasks")
        player.expectPage("TasksPage").expectTicked(0)
    }

    @Scenario
    fun `a task done is announced with a title, and ticked on the tab, also after rejoining`() = scenario {
        val player = puppet("Player")

        player.createGroup("Keep")
        player.expectTitle(FIRST_TASK)
        player.command("tasks")
        player.expectPage("TasksPage").expectTicked(1)

        player.closePage()
        player.rejoin()
        player.command("tasks")
        player.expectPage("TasksPage").expectTicked(1)
    }

    @Scenario
    fun `the title waits until the menu is closed`() = scenario {
        val player = puppet("Player")
        player.command("tasks")
        player.expectPage("TasksPage")

        action("${player.name} does the first task") { service.complete(player.uuid, list.tasks.first().id) }
        player.expectNoTitle(FIRST_TASK)
        player.closePage()
        player.expectTitle(FIRST_TASK)
    }

    @Scenario
    fun `new players have Getting Started on screen, and it stays hidden once they hide it`() = scenario {
        val player = puppet("Player")
        val hud = player.expectHud(CornerHud.KEY)
        hud.expectShown("#Pinned")
        hud.expectText("#TaskName", "Join a group")
        action("${player.name} does the first task") { service.complete(player.uuid, list.tasks.first().id) }
        hud.expectText("#TaskName", "Craft a Reinforcement Workbench")

        player.command("tasks")
        player.expectPage("TasksPage").click("#PinButton")
        player.expectNoHud(CornerHud.KEY)
        player.closePage()
        player.rejoin()
        player.expectHud(CornerHud.KEY).expectShown("#Pinned", shown = false)

        player.command("tasks")
        player.expectPage("TasksPage").click("#PinButton")
        player.expectHud(CornerHud.KEY).expectShown("#Pinned")
    }

    @Scenario
    fun `a task done while the tab is open is ticked there, and the list can still be picked`() = scenario {
        val player = puppet("Player")
        player.command("tasks")
        val page = player.expectPage("TasksPage")
        page.expectTicked(0)

        action("${player.name} does the first task") { service.complete(player.uuid, list.tasks.first().id) }
        page.expectTicked(1)

        page.click(page.selectorFor("\"${GettingStarted.ID}\"", "#TaskLists["))
        player.expectSeesOpenPage()
        page.expectShown("#TaskLists[0] #Marker")
        page.expectTicked(1)
    }

    @Scenario
    fun `another list can be picked and pinned in place of Getting Started`() = scenario {
        val player = puppet("Player")
        player.command("tasks")
        val page = player.expectPage("TasksPage")

        page.click(page.selectorFor("\"${ReinforcementTasks.ID}\"", "#TaskLists["))
        player.expectSeesOpenPage()
        page.expectShown("#TaskLists[1] #Marker")
        page.expectShown("#TaskLists[0] #Marker", shown = false)
        page.click("#PinButton")
        player.expectHud(CornerHud.KEY).expectText("#TaskName", "Inspect a reinforced block")
    }

    @Scenario
    fun `finishing the list is announced with its name, and takes it off the screen`() = scenario {
        val player = puppet("Player")
        val last = list.tasks.last().id
        action("${player.name} has done all but the last") {
            service.load(mapOf(player.uuid to list.tasks.map { it.id }.toSet() - last))
        }
        player.expectHud(CornerHud.KEY).expectShown("#Pinned")

        action("${player.name} does ${last.task}") { service.complete(player.uuid, last) }
        player.expectTitle(LIST_NAME)
        player.expectHud(CornerHud.KEY).expectShown("#Pinned", shown = false)

        player.command("tasks")
        val page = player.expectPage("TasksPage")
        // It opens on the next list they haven't finished
        page.expectShown("#TaskLists[1] #Marker")
        page.click(page.selectorFor("\"${GettingStarted.ID}\"", "#TaskLists["))
        player.expectSeesOpenPage()
        page.expectShown("#TaskLists[0] #Marker")
        page.expectTicked(list.tasks.size)
        page.expectShown("#PinButton", shown = false)
    }

    /**
     * Expect the page to list every task, with the first [count] ticked.
     */
    private fun PageView.expectTicked(count: Int) = list.tasks.indices.forEach {
        expectShown("#TaskRows[$it] #Check", shown = it < count)
        expectShown("#TaskRows[$it] #Done", shown = it < count)
    }

    private companion object {
        const val FIRST_TASK = "horizons-tasks.getting-started.group.name"
        const val LIST_NAME = "horizons-tasks.getting-started.name"
    }
}
