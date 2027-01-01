package net.civhorizons.horizons.tasks.gettingstarted

import kotlin.test.Test
import kotlin.test.assertEquals

class GettingStartedTest {

    @Test
    fun `linking is only on the list where players can link`() {
        val all = GettingStarted.list(canLink = true).tasks.map { it.id }
        assertEquals(all - GettingStarted.LINK_DISCORD, GettingStarted.list(canLink = false).tasks.map { it.id })
        assertEquals(5, all.size)
    }
}
