package net.civhorizons.horizons.player

import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.player.data.HorizonsPlayer
import net.civhorizons.horizons.player.data.PlayerRepository
import net.civhorizons.horizons.player.data.PlayerWriteDomain
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Tag("integration")
class PlayerServiceTest {

    private val id = UUID.randomUUID()
    private val repository = PlayerRepository(TestDatabase.dataSource)

    private lateinit var writer: DatabaseWriter
    private lateinit var service: PlayerService

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        service = PlayerService(writer.register(PlayerWriteDomain))
    }

    private fun flush() = assertTrue(writer.flushOnce())

    @Test
    fun `a player is new only on their first join`() {
        assertTrue(service.join(id, "Alice", now = 1_800_000_000_000L))
        assertFalse(service.join(id, "Alice", now = 1_800_000_100_000L))
        assertEquals(HorizonsPlayer(id, 1_800_000_000_000L, "Alice", 1_800_000_100_000L), service[id])
    }

    @Test
    fun `a player is saved and still known after a restart`() {
        service.join(id, "Alice", now = 1_800_000_000_000L)
        flush()

        val saved = HorizonsPlayer(id, 1_800_000_000_000L, "Alice", 1_800_000_000_000L)
        assertEquals(mapOf(id to saved), repository.loadAll())

        val restarted = PlayerService(writer.register(PlayerWriteDomain))
        restarted.load(repository.loadAll())
        assertFalse(restarted.join(id, "Alice"))
    }

    @Test
    fun `a player who comes back with a new name is found by it`() {
        service.join(id, "Alice", now = 1_800_000_000_000L)
        service.join(id, "Bobby", now = 1_800_000_100_000L)
        service.join(UUID.randomUUID(), "Carol")
        flush()

        val restarted = PlayerService(writer.register(PlayerWriteDomain))
        restarted.load(repository.loadAll())
        val bobby = HorizonsPlayer(id, 1_800_000_000_000L, "Bobby", 1_800_000_100_000L)
        assertEquals(listOf(bobby), restarted.search("BOB"))
        assertEquals(emptyList(), restarted.search("alice"))
    }
}
