package net.civhorizons.horizons.menu.data

import net.civhorizons.horizons.menu.data.MenuPrompts.Companion.DURATION_MILLIS
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuPromptsTest {

    private val prompts = MenuPrompts()
    private val connection = Any()

    @Test
    fun `a prompt ends by itself, and changing worlds doesn't restart it`() {
        assertFalse(prompts.isShown(connection, 0))
        prompts.start(connection, 0)
        prompts.start(connection, DURATION_MILLIS / 2)
        assertTrue(prompts.isShown(connection, DURATION_MILLIS - 1))
        assertFalse(prompts.isShown(connection, DURATION_MILLIS))

        prompts.start(connection, DURATION_MILLIS * 2)
        assertFalse(prompts.isShown(connection, DURATION_MILLIS * 2))
    }

    @Test
    fun `a dismissed prompt stays away until the player joins again`() {
        prompts.start(connection, 0)
        prompts.dismiss(connection)
        prompts.start(connection, 1)
        assertFalse(prompts.isShown(connection, 1))

        val next = Any()
        prompts.start(next, 2)
        prompts.forget(connection)
        assertTrue(prompts.isShown(next, 2))
    }
}
