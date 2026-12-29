package net.civhorizons.horizons.chat.task

import net.civhorizons.horizons.chat.ChatConfig
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class AnnouncementsTest {

    @Test
    fun `every message comes up once before any repeats`() {
        val messages = List(10) { "message $it" }
        val announcements = announcements(messages, Random(1))

        val rounds = List(3) { List(messages.size) { announcements.next() } }

        rounds.forEach { assertEquals(messages.toSet(), it.toSet()) }
        assertNotEquals(rounds[0], rounds[1])
    }

    @Test
    fun `a new round never starts with the message just sent`() {
        val announcements = announcements(listOf("a", "b", "c"), Random(1))

        val sent = List(300) { announcements.next() }

        sent.zipWithNext().forEach { (before, after) -> assertNotEquals(before, after) }
    }

    @Test
    fun `a single message repeats`() {
        val announcements = announcements(listOf("only"))

        assertEquals(listOf<String?>("only", "only"), List(2) { announcements.next() })
    }

    @Test
    fun `blank messages are left out, and no messages give nothing`() {
        assertNull(announcements(listOf("", " ")).next())
        assertNull(announcements(emptyList()).next())
    }

    @Test
    fun `settings read back as written`() {
        val config = ChatConfig(
            ChatConfig.Announcements(enabled = false, intervalMinutes = 5, messages = listOf("one", "two")),
        )

        val read = ChatConfig.CODEC.decode(ChatConfig.CODEC.encode(config))!!.announcements

        assertEquals(false, read.enabled)
        assertEquals(5, read.intervalMinutes)
        assertEquals(listOf("one", "two"), read.messages)
    }

    private fun announcements(messages: List<String>, random: Random = Random.Default) =
        Announcements(ChatConfig.Announcements(messages = messages), random)
}
