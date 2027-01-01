package net.civhorizons.horizons.tasks

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.scenario
import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted
import net.civhorizons.puppet.scenario.PageView
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import kotlin.time.Duration.Companion.milliseconds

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
    fun `a task done is announced, and ticked on the tab, also after rejoining`() = scenario {
        val player = puppet("Player")

        player.createGroup("Keep")
        player.expectNotification(TASK_DONE)
        player.command("tasks")
        player.expectPage("TasksPage").expectTicked(1)

        player.closePage()
        player.rejoin()
        player.command("tasks")
        player.expectPage("TasksPage").expectTicked(1)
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
    fun `finishing the list is announced once, after its last task`() = scenario {
        val player = puppet("Player")
        for (task in list.tasks) {
            player.expectNoNotification(LIST_DONE, during = 100.milliseconds)
            action("${player.name} does ${task.id.task}") { service.complete(player.uuid, task.id) }
        }
        player.expectNotification(LIST_DONE)
        pause(500.milliseconds)
        expect("${player.name} was told once") {
            val times = player.notifications.count { it.key == LIST_DONE }
            if (times != 1) fail("Told $times times")
        }

        player.command("tasks")
        player.expectPage("TasksPage").expectTicked(list.tasks.size)
    }

    /**
     * Expect the page to list every task, with the first [count] ticked.
     */
    private fun PageView.expectTicked(count: Int) = list.tasks.indices.forEach {
        expectShown("#TaskRows[$it] #Check", shown = it < count)
        expectShown("#TaskRows[$it] #Done", shown = it < count)
    }

    private companion object {
        const val TASK_DONE = "horizons-tasks.notify.task"
        const val LIST_DONE = "horizons-tasks.notify.list"
    }
}
