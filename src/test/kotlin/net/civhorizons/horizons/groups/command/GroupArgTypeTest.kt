package net.civhorizons.horizons.groups.command

import net.civhorizons.horizons.groups.resource.GroupComponent
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class GroupArgTypeTest {

    private val owner = UUID.randomUUID()
    private val groups = listOf("Miners Guild", "farmers", "Miners")
        .map { GroupComponent.createDefault(it, owner, "Alice") }

    @Test
    fun `suggests every group alphabetically when nothing is typed`() {
        assertEquals(listOf("farmers", "Miners", "Miners Guild"), GroupArgType.suggestions("", groups))
    }

    @Test
    fun `filters by prefix ignoring case`() {
        assertEquals(listOf("Miners", "Miners Guild"), GroupArgType.suggestions("min", groups))
        assertEquals(listOf("Miners Guild"), GroupArgType.suggestions("miners g", groups))
    }

    @Test
    fun `stops suggesting once a message follows the name`() {
        assertEquals(emptyList(), GroupArgType.suggestions("farmers hello", groups))
    }
}
