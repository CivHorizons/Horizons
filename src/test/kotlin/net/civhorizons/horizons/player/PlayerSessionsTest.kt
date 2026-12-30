package net.civhorizons.horizons.player

import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.sql.uuid
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.player.data.PlayerRepository
import net.civhorizons.horizons.player.data.PlayerSessionRepository
import net.civhorizons.horizons.player.data.PlayerSessionWriteDomain
import net.civhorizons.horizons.player.data.PlayerSessions
import net.civhorizons.horizons.player.data.PlayerWriteDomain
import org.junit.jupiter.api.Tag
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Tag("integration")
class PlayerSessionsTest {

    private val id = UUID.randomUUID()
    private val connection = Any()

    private lateinit var writer: DatabaseWriter
    private lateinit var players: PlayerService
    private lateinit var sessions: PlayerSessions

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        players = PlayerService(writer.register(PlayerWriteDomain))
        sessions = PlayerSessions(players, writer.register(PlayerSessionWriteDomain))
        players.join(id, "Alice", now = START)
    }

    private fun flush() = assertTrue(writer.flushOnce())

    /**
     * The saved start and end of each of the player's sessions, oldest first.
     */
    private fun saved(): List<Pair<Long, Long?>> {
        flush()
        val result = mutableListOf<Pair<Long, Long?>>()
        TestDatabase.dataSource.connection.use { connection ->
            val sql = "SELECT player_id, started_at, ended_at FROM player_session ORDER BY started_at"
            connection.query(sql) { row ->
                assertEquals(id, row.uuid("player_id"))
                result += row.getTimestamp("started_at").time to row.getTimestamp("ended_at")?.time
            }
        }
        return result
    }

    private fun savedLastSeen(): Long? {
        flush()
        return PlayerRepository(TestDatabase.dataSource).loadAll().getValue(id).lastSeenAt
    }

    @Test
    fun `a session is saved when it starts, and again when it ends`() {
        sessions.start(connection, id, now = START)
        assertEquals(listOf<Pair<Long, Long?>>(START to null), saved())

        sessions.end(connection, now = START + 5_000)
        assertEquals(listOf<Pair<Long, Long?>>(START to START + 5_000), saved())
        assertEquals(START + 5_000, savedLastSeen())
    }

    @Test
    fun `changing worlds doesn't start another session`() {
        sessions.start(connection, id, now = START)
        sessions.start(connection, id, now = START + 1_000)

        assertEquals(listOf<Pair<Long, Long?>>(START to null), saved())
    }

    @Test
    fun `an old connection closing again doesn't end the session on a new one`() {
        sessions.start(connection, id, now = START)
        sessions.end(connection, now = START + 1_000)
        sessions.start(Any(), id, now = START + 2_000)
        sessions.end(connection, now = START + 3_000)

        assertEquals(listOf(START to START + 1_000, START + 2_000 to null), saved())
    }

    @Test
    fun `a clock set back during a session doesn't end it before it started`() {
        sessions.start(connection, id, now = START)
        sessions.end(connection, now = START - 1_000)

        assertEquals(listOf<Pair<Long, Long?>>(START to START), saved())
    }

    @Test
    fun `everyone's session ends when the server stops`() {
        sessions.start(connection, id, now = START)
        sessions.start(Any(), id, now = START + 1_000)
        sessions.endAll(now = START + 2_000)

        assertEquals(listOf<Pair<Long, Long?>>(START to START + 2_000, START + 1_000 to START + 2_000), saved())
    }

    @Test
    fun `a session cut off by a crash ends when the player was last seen`() {
        val finished = Any()
        sessions.start(finished, id, now = START - 10_000)
        sessions.end(finished, now = START - 5_000)
        sessions.start(connection, id, now = START)
        sessions.markSeen(now = START + 60_000)
        flush()

        assertEquals(1, PlayerSessionRepository(TestDatabase.dataSource).endUnfinished())
        assertEquals(
            listOf<Pair<Long, Long?>>(START - 10_000 to START - 5_000, START to START + 60_000),
            saved(),
        )
    }

    private companion object {
        const val START = 1_800_000_000_000L
    }
}
