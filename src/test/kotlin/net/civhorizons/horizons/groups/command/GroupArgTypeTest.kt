package net.civhorizons.horizons.groups.command

import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.groups.model.Group
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class GroupArgTypeTest {

    private val owner = UUID.randomUUID()
    private val groups = listOf("Miners Guild", "farmers", "Miners")
        .map { defaultGroup(it, owner, "Alice") }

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

    @Test
    fun `suggests subgroups by their path`() {
        val miners = groups.first { it.name == "Miners" }
        val vault = Group(name = "Vault", parent = miners.uuid).also { it.parentGroup = miners }
        val all = groups + vault

        assertEquals(listOf("Miners", "Miners Guild", "Miners/Vault"), GroupArgType.suggestions("miners", all))
        assertEquals(listOf("Miners/Vault"), GroupArgType.suggestions("Miners/", all))
    }
}
