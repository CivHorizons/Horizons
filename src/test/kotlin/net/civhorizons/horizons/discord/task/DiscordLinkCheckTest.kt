package net.civhorizons.horizons.discord.task

import com.hypixel.hytale.event.EventBus
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.discord.BotDatabase
import net.civhorizons.horizons.discord.data.LinkedAccountRepository
import net.civhorizons.horizons.discord.event.PlayerLinkDiscordEvent
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@Tag("integration")
class DiscordLinkCheckTest {

    private val bot = BotDatabase()
    private val eventBus = EventBus(false)
    private val check = DiscordLinkCheck(LinkedAccountRepository(TestDatabase.dataSource), { it.run() }, eventBus)
    private val fired = mutableListOf<UUID>()

    @BeforeTest
    fun setUp() {
        bot.createSchema()
        bot.createTable()
        eventBus.registerGlobal(PlayerLinkDiscordEvent::class.java) { fired += it.player }
    }

    @AfterTest
    fun removeBot() = bot.remove()

    private fun firedByCheck(): List<UUID> {
        fired.clear()
        check.check()
        return fired.toList()
    }

    @Test
    fun `each new link fires once, and those from before the start don't`() {
        val (existing, first, second) = List(3) { UUID.randomUUID() }
        bot.link(existing)
        check.skipExisting()
        assertEquals(emptyList(), firedByCheck())

        bot.link(first)
        assertEquals(listOf(first), firedByCheck())
        assertEquals(emptyList(), firedByCheck())

        bot.link(second)
        assertEquals(listOf(second), firedByCheck())
    }

    @Test
    fun `the first link ever fires`() {
        check.skipExisting()
        val player = UUID.randomUUID()
        bot.link(player)
        assertEquals(listOf(player), firedByCheck())
    }

    @Test
    fun `a link saved after a newer one still fires`() {
        check.skipExisting()
        val (newer, late) = List(2) { UUID.randomUUID() }
        bot.link(newer)
        assertEquals(listOf(newer), firedByCheck())

        bot.link(late, "now() - interval '10 seconds'")
        assertEquals(listOf(late), firedByCheck())
        assertEquals(emptyList(), firedByCheck())
    }

    @Test
    fun `linking again after unlinking fires again`() {
        check.skipExisting()
        val player = UUID.randomUUID()
        bot.link(player, unlinkedAt = "now()")
        assertEquals(emptyList(), firedByCheck())
        bot.link(player)
        assertEquals(listOf(player), firedByCheck())
    }

    @Test
    fun `unlinking the newest doesn't fire older links again`() {
        val (old, recent, newest) = List(3) { UUID.randomUUID() }
        bot.link(old, "now() - interval '90 seconds'")
        bot.link(recent, "now() - interval '45 seconds'")
        bot.link(newest)
        check.skipExisting()
        assertEquals(emptyList(), firedByCheck())

        bot.unlink(newest)
        assertEquals(emptyList(), List(2) { firedByCheck() }.flatten())
    }
}
