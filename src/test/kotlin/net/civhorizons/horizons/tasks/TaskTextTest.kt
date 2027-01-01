package net.civhorizons.horizons.tasks

import net.civhorizons.horizons.tasks.gettingstarted.GettingStarted
import net.civhorizons.horizons.tasks.reinforcement.ReinforcementTasks
import net.civhorizons.horizons.tasks.ui.TasksPage
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

class TaskTextTest {

    private val lists = listOf(GettingStarted.list(canLink = true), ReinforcementTasks.list(repairDelaySeconds = 30f))

    @Test
    fun `everything the lists say has a text`() {
        val texts = Properties().apply {
            load(checkNotNull(TasksPage::class.java.getResourceAsStream(LANG)) { "$LANG is missing" })
        }
        val messages = lists.flatMap { list ->
            listOf(list.name, list.description) + list.tasks.flatMap { listOf(it.name, it.description) }
        }
        val keys = messages.map { it.messageId!!.removePrefix("horizons-tasks.") }
        assertEquals(emptyList(), keys.filter { texts.getProperty(it).isNullOrBlank() })
    }

    @Test
    fun `no two lists or tasks share an id`() {
        val tasks = lists.flatMap { it.tasks }.map { it.id }
        assertEquals(tasks.distinct(), tasks)
        assertEquals(lists.size, lists.distinctBy { it.id }.size)
    }

    private companion object {
        const val LANG = "/Server/Languages/en-US/horizons-tasks.lang"
    }
}
