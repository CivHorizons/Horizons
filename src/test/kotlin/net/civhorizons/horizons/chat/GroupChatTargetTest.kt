package net.civhorizons.horizons.chat

import net.civhorizons.horizons.chat.ChatService.Target
import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.groups.model.Group
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GroupChatTargetTest {

    private val owner = UUID.randomUUID()
    private val miners = group("Miners")
    private val minersGuild = group("Miners Guild")
    private val farmers = group("Farmers")
    private val groups = listOf(miners, minersGuild, farmers)

    private fun group(name: String) = defaultGroup(name, owner, "Alice")

    @Test
    fun `finds a group with no message`() {
        assertEquals(Target.Found(farmers, ""), ChatService.findTarget("farmers", groups))
    }

    @Test
    fun `splits the message from the group name`() {
        assertEquals(Target.Found(farmers, "hello there"), ChatService.findTarget("Farmers hello there", groups))
    }

    @Test
    fun `prefers the longest matching name`() {
        assertEquals(Target.Found(minersGuild, "hi"), ChatService.findTarget("miners guild hi", groups))
        assertEquals(Target.Found(miners, "go"), ChatService.findTarget("Miners go", groups))
    }

    @Test
    fun `needs a word break after the name`() {
        assertIs<Target.NotFound>(ChatService.findTarget("Farmersville hi", groups))
    }

    @Test
    fun `reports unknown groups by their first word`() {
        assertEquals(Target.NotFound("Fishers"), ChatService.findTarget("Fishers hi", groups))
    }

    @Test
    fun `finds subgroups by their path`() {
        val roads = Group(name = "Roads", parent = minersGuild.uuid).also { it.parentGroup = minersGuild }
        val all = groups + roads

        assertEquals(Target.Found(roads, "hi"), ChatService.findTarget("Miners Guild/roads hi", all))
        assertEquals(Target.Found(minersGuild, "roads hi"), ChatService.findTarget("Miners Guild roads hi", all))
        assertIs<Target.NotFound>(ChatService.findTarget("Roads hi", all))
    }
}
