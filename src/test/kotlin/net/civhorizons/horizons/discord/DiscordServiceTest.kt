package net.civhorizons.horizons.discord

import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.discord.data.LinkCodeRepository
import net.civhorizons.horizons.discord.data.LinkedAccountRepository
import net.civhorizons.horizons.discord.model.LinkCode
import org.junit.jupiter.api.Tag
import java.util.UUID
import java.util.concurrent.CompletionException
import java.util.concurrent.Executor
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

@Tag("integration")
class DiscordServiceTest {

    private val player = UUID.randomUUID()
    private val other = UUID.randomUUID()

    // Saves wait here until the test runs them
    private val queue = ArrayDeque<Runnable>()

    @BeforeTest
    fun setUp() = TestDatabase.reset()

    private fun service(executor: Executor = Executor { it.run() }, newCode: (UUID) -> LinkCode = LinkCode::random) =
        DiscordService(
            LinkCodeRepository(TestDatabase.dataSource),
            LinkedAccountRepository(TestDatabase.dataSource),
            executor,
            10.minutes,
            newCode,
        )

    private fun DiscordService.code(player: UUID): LinkCode = assertNotNull(requestCode(player)).join()

    private fun saved(): Set<LinkCode> = buildSet {
        TestDatabase.dataSource.connection.use { connection ->
            connection.query("SELECT id, player_id, code FROM discord_link_code") {
                add(LinkCode(it.uuid("id"), it.uuid("player_id"), it.getString("code")))
            }
        }
    }

    private fun execute(sql: String) = TestDatabase.dataSource.connection.use { connection ->
        connection.createStatement().use { it.executeUpdate(sql) }
    }

    @Test
    fun `a code is saved with its lifetime`() {
        val code = service().code(player)

        assertEquals(setOf(code), saved())
        TestDatabase.dataSource.connection.use { connection ->
            connection.query("SELECT extract(epoch FROM expires_at - created_at) AS seconds FROM discord_link_code") {
                assertEquals(600, it.getInt("seconds"))
            }
        }
    }

    @Test
    fun `a new code replaces the player's last one, and no one else's`() {
        val service = service()
        service.code(player)
        val others = service.code(other)

        assertEquals(setOf(service.code(player), others), saved())
    }

    @Test
    fun `expired codes are deleted when another is given`() {
        val service = service()
        service.code(player)
        execute(
            "UPDATE discord_link_code SET created_at = now() - interval '2 hours', " +
                "expires_at = now() - interval '1 hour'",
        )

        assertEquals(setOf(service.code(other)), saved())
    }

    @Test
    fun `a code another player has is not given out again`() {
        val codes = ArrayDeque(listOf("AAAAAA", "AAAAAA", "BBBBBB"))
        val service = service { LinkCode(UUID.randomUUID(), it, codes.removeFirst()) }

        assertEquals("AAAAAA", service.code(player).code)
        assertEquals("BBBBBB", service.code(other).code)
        assertEquals(setOf("AAAAAA", "BBBBBB"), saved().map { it.code }.toSet())
    }

    @Test
    fun `no code is given if none can be saved, and the player can try again`() {
        val service = service { LinkCode(UUID.randomUUID(), it, "AAAAAA") }
        service.code(player)

        repeat(2) {
            assertFailsWith<CompletionException> { service.code(other) }
        }
    }

    @Test
    fun `a player is given one code at a time, only once it's saved`() {
        val service = service(queue::add)
        val first = assertNotNull(service.requestCode(player))

        assertNull(service.requestCode(player))
        assertNotNull(service.requestCode(other))
        assertTrue(!first.isDone && saved().isEmpty())

        queue.removeFirst().run()
        assertEquals(setOf(first.join()), saved())
        assertNotNull(service.requestCode(player))
    }
}
