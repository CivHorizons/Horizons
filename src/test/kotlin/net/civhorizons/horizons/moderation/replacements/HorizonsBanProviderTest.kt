package net.civhorizons.horizons.moderation.replacements

import com.hypixel.hytale.server.core.Message
import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.moderation.ModerationService
import net.civhorizons.horizons.moderation.data.BanWriteDomain
import net.civhorizons.horizons.moderation.data.ModerationRepository
import net.civhorizons.horizons.moderation.data.WarningWriteDomain
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.Offense
import net.civhorizons.horizons.moderation.model.Penalty
import org.junit.jupiter.api.Tag
import java.time.Instant
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import com.hypixel.hytale.server.core.modules.accesscontrol.ban.Ban as HytaleBan

@Tag("integration")
class HorizonsBanProviderTest {

    private val player = UUID.randomUUID()
    private val staff = UUID.randomUUID()

    private lateinit var service: ModerationService
    private lateinit var provider: HorizonsBanProvider

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        val writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        service = ModerationService(
            ModerationRepository(TestDatabase.dataSource),
            writer.register(BanWriteDomain),
            writer.register(WarningWriteDomain),
            offenses = emptyMap(),
            onBan = {},
            onWarn = {},
        )
        provider = HorizonsBanProvider(service) { Message.raw("Banned: ${it.reason}") }
    }

    private fun isRefused() = provider.getDisconnectReason(player).join().isPresent

    private fun hytaleBan(by: UUID) = HytaleBan(player, by, Instant.now(), null, "Cheating")

    @Test
    fun `a player banned from the game is refused`() {
        assertFalse(isRefused())
        service.ban(player, "Alice", BanScope.GAME_AND_DISCORD, "Cheating", staff)

        assertEquals("Banned: Cheating", provider.getDisconnectReason(player).join().get().rawText)
        assertEquals(staff, provider.getBan(player)?.by)
        assertEquals(listOf(player), provider.bans.map { it.target })
    }

    @Test
    fun `a player banned only from Discord can join, and still be banned from the game`() {
        service.ban(player, "Alice", BanScope.DISCORD, "Spamming", staff)
        assertFalse(isRefused())
        assertFalse(provider.hasBan(player))
        assertFalse(provider.removeBan(player))

        assertTrue(provider.addBan(hytaleBan(staff)))
        assertTrue(isRefused())
        assertTrue(provider.removeBan(player))
        assertEquals(listOf(BanScope.DISCORD), service.getActiveBans(player).map { it.scope })
    }

    @Test
    fun `lifting a ban lets the player in even if they are under several`() {
        val month = Penalty.TemporaryBan(30.days)
        val both = Offense("HateSpeech", "Hate speech", setOf(BanScope.GAME_AND_DISCORD), listOf(month))
        val game = Offense("Cheating", "Cheating", setOf(BanScope.GAME), listOf(Penalty.PermanentBan))
        listOf(both, game).forEach {
            service.penalize(player, "Alice", it, it.penalties.single(), "Seen in chat", staff)
        }
        assertEquals(2, service.getActiveBans(player).size)

        assertTrue(provider.removeBan(player))
        assertFalse(isRefused())
    }

    @Test
    fun `bans given with Hytale's command are recorded`() {
        assertTrue(provider.addBan(hytaleBan(by = UUID(0, 0))))
        assertFalse(provider.addBan(hytaleBan(staff)))

        val ban = assertNotNull(service.getGameBan(player))
        assertEquals("Cheating", ban.reason)
        assertNull(ban.issuer)

        assertTrue(provider.removeBan(player))
        assertFalse(isRefused())
        assertNotNull(service.getRecord(player).bans.single().lift)
    }
}
