package net.civhorizons.horizons.tasks

import net.civhorizons.horizons.Horizons
import net.civhorizons.horizons.tasks.model.TaskId
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.ScenarioContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Scenario steps for task lists.
 */
interface TaskSteps : ScenarioContext {

    val tasks: TasksService get() = Horizons.instance.tasksModule.service

    /**
     * Expect [player] to have done exactly [done] of the [list] with that id. Other lists don't matter, as one action
     * can count for several.
     */
    fun expectTasksDone(list: String, player: Actor, done: Set<TaskId>, within: Duration = 2.seconds) {
        fun found() = tasks.lists.single { it.id == list }.tasks.map { it.id }
            .filterTo(HashSet()) { tasks.isDone(player.uuid, it) }
        eventually(
            "${player.name} has done ${done.map { it.task }} of $list",
            within = within,
            explain = { "They have done ${found()}" },
        ) { found() == done }
    }
}
