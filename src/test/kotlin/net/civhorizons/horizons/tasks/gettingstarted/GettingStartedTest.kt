package net.civhorizons.horizons.tasks.gettingstarted

import net.civhorizons.horizons.tasks.ui.TasksPage
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

class GettingStartedTest {

    @Test
    fun `linking is only on the list where players can link`() {
        val all = GettingStarted.list(canLink = true).tasks.map { it.id }
        assertEquals(all - GettingStarted.LINK_DISCORD, GettingStarted.list(canLink = false).tasks.map { it.id })
        assertEquals(5, all.size)
    }

    @Test
    fun `everything the list says has a text`() {
        val texts = Properties().apply {
            load(checkNotNull(TasksPage::class.java.getResourceAsStream(LANG)) { "$LANG is missing" })
        }
        val list = GettingStarted.list(canLink = true)
        val messages = listOf(list.name, list.description) + list.tasks.flatMap { listOf(it.name, it.description) }
        val keys = messages.map { it.messageId!!.removePrefix("horizons-tasks.") }
        assertEquals(emptyList(), keys.filter { texts.getProperty(it).isNullOrBlank() })
    }

    private companion object {
        const val LANG = "/Server/Languages/en-US/horizons-tasks.lang"
    }
}
