package net.civhorizons.horizons.discord.data

import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.discord.BotDatabase
import org.junit.jupiter.api.Tag
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Tag("integration")
class LinkedAccountRepositoryTest {

    private val repository = LinkedAccountRepository(TestDatabase.dataSource)
    private val bot = BotDatabase()

    @AfterTest
    fun removeBot() = bot.remove()

    @Test
    fun `links can only be read once the bot is set up`() {
        assertFalse(repository.isAvailable())
        bot.createSchema()
        assertFalse(repository.isAvailable())
        bot.createTable()
        assertTrue(repository.isAvailable())
    }

    @Test
    fun `only players who are linked now count`() {
        bot.createSchema()
        bot.createTable()
        val (linked, unlinked, relinked, never) = List(4) { UUID.randomUUID() }
        bot.link(linked)
        bot.link(unlinked, unlinkedAt = "now()")
        bot.link(relinked, unlinkedAt = "now()")
        bot.link(relinked)

        assertEquals(
            listOf(true, false, true, false),
            listOf(linked, unlinked, relinked, never).map(repository::isLinked),
        )
    }

    @Test
    fun `links after a time are found oldest first, without those removed since`() {
        bot.createSchema()
        bot.createTable()
        val (before, older, newer, unlinked) = List(4) { UUID.randomUUID() }
        bot.link(before, "'2026-01-01T00:00Z'")
        bot.link(newer, "'2026-01-03T00:00Z'")
        bot.link(older, "'2026-01-02T00:00Z'")
        bot.link(unlinked, "'2026-01-02T00:00Z'", unlinkedAt = "now()")

        val found = repository.linkedAfter(OffsetDateTime.parse("2026-01-01T00:00Z"))
        assertEquals(listOf(older, newer), found.map { it.player })
    }
}
