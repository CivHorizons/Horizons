package net.civhorizons.horizons.tasks.model

/**
 * The first [task] a player hasn't done on the [list] they pinned.
 *
 * @param done how many of the list's tasks they have done
 */
data class PinnedTask(val list: TaskList, val task: Task, val done: Int)
