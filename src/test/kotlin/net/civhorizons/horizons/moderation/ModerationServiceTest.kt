package net.civhorizons.horizons.moderation

import net.civhorizons.horizons.database.TestDatabase
import net.civhorizons.horizons.database.sql.query
import net.civhorizons.horizons.database.writer.DatabaseWriter
import net.civhorizons.horizons.metrics.testMetrics
import net.civhorizons.horizons.moderation.data.BanWriteDomain
import net.civhorizons.horizons.moderation.data.ModerationRepository
import net.civhorizons.horizons.moderation.data.WarningWriteDomain
import net.civhorizons.horizons.moderation.model.Ban
import net.civhorizons.horizons.moderation.model.BanLift
import net.civhorizons.horizons.moderation.model.BanScope
import net.civhorizons.horizons.moderation.model.ModerationResult
import net.civhorizons.horizons.moderation.model.Penalty
import net.civhorizons.horizons.moderation.model.PlayerRecord
import net.civhorizons.horizons.moderation.model.Warning
import org.junit.jupiter.api.Tag
import java.sql.SQLException
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

@Tag("integration")
class ModerationServiceTest {

    private val player = UUID.randomUUID()
    private val staff = UUID.randomUUID()
    private val offenses = ModerationConfig().readOffenses()
    private val enforced = mutableListOf<Ban>()
    private val told = mutableListOf<Warning>()

    private lateinit var writer: DatabaseWriter
    private lateinit var service: ModerationService

    @BeforeTest
    fun setUp() {
        TestDatabase.reset()
        enforced.clear()
        told.clear()
        writer = DatabaseWriter(TestDatabase.dataSource, 1000, testMetrics(), TestDatabase::logSevere)
        service = newService()
    }

    private fun newService() = ModerationService(
        ModerationRepository(TestDatabase.dataSource),
        writer.register(BanWriteDomain),
        writer.register(WarningWriteDomain),
        offenses,
        enforced::add,
        told::add,
    )

    private fun ban(
        scope: BanScope = BanScope.GAME,
        reason: String = "Cheating",
        expiresAt: Long? = null,
        now: Long = NOW,
    ) = service.ban(player, "Alice", scope, reason, staff, expiresAt, notes = "Seen flying", now = now)

    private fun <T> success(result: ModerationResult<T>): T =
        assertIs<ModerationResult.Success<T>>(result).value

    /**
     * The player's record as a restarted server would load it.
     */
    private fun reloaded(): PlayerRecord {
        assertTrue(writer.flushOnce())
        return newService().also { it.load() }.getRecord(player)
    }

    @Test
    fun `a ban without an expiry never ends, and is put into effect`() {
        val ban = success(ban())

        assertEquals(ban, service.getGameBan(player, Long.MAX_VALUE))
        assertEquals(listOf(ban), enforced)
    }

    @Test
    fun `a ban ends when it expires, and stays on record`() {
        val ban = success(ban(expiresAt = NOW + 100))

        assertNotNull(service.getGameBan(player, NOW + 99))
        assertNull(service.getGameBan(player, NOW + 100))
        assertEquals(listOf(ban), service.getRecord(player).bans)
    }

    @Test
    fun `only a ban that covers the game keeps a player out of it`() {
        val ban = success(ban(BanScope.DISCORD))

        assertNull(service.getGameBan(player, NOW))
        assertEquals(listOf(ban), service.getActiveBans(player, NOW))
    }

    @Test
    fun `a banned player can't be given a ban that adds nothing, until theirs is over`() {
        val first = success(ban(expiresAt = NOW + 100))
        assertEquals(ModerationResult.Error.ALREADY_BANNED, ban(expiresAt = NOW + 100, now = NOW + 50))
        val second = success(ban(expiresAt = NOW + 200, now = NOW + 100))

        assertEquals(listOf(first, second), enforced)
        assertEquals(PlayerRecord(listOf(first, second)), reloaded())
    }

    @Test
    fun `a player is told about a warning until they confirm it`() {
        val first = success(service.warn(player, "Alice", "Spamming", staff, now = NOW))
        val second = success(service.warn(player, "Alice", "Spamming again", staff, now = NOW + 1))
        assertEquals(listOf(first, second), told)
        assertEquals(listOf(first, second), reloaded().unconfirmedWarnings())

        service.confirm(player, first.id, NOW + 2)
        service.confirm(player, first.id, NOW + 3)

        val record = reloaded()
        assertEquals(listOf(second), record.unconfirmedWarnings())
        assertEquals(listOf(first.copy(confirmedAt = NOW + 2), second), record.warnings)
    }

    @Test
    fun `nobody can confirm another player's warning`() {
        val warning = success(service.warn(player, "Alice", "Spamming", staff, now = NOW))

        service.confirm(staff, warning.id, NOW + 1)

        assertEquals(listOf(warning), reloaded().unconfirmedWarnings())
    }

    @Test
    fun `a longer ban without a standard offense replaces a shorter one too`() {
        val first = success(ban(expiresAt = NOW + 100))
        val second = success(ban(now = NOW + 50))

        assertEquals(listOf(second), service.getActiveBans(player, NOW + 50))
        val record = service.getRecord(player)
        assertEquals(listOf(first.id), record.replacedWhenGiven(second).map { it.id })
    }

    @Test
    fun `game and Discord bans are given and lifted apart, but not twice`() {
        val discord = success(ban(BanScope.DISCORD))
        val game = success(ban(BanScope.GAME))
        assertEquals(ModerationResult.Error.ALREADY_BANNED, ban(BanScope.GAME_AND_DISCORD))

        success(service.unban(player, game.id, staff, now = NOW))
        assertNull(service.getGameBan(player, NOW))
        assertEquals(listOf(discord), service.getActiveBans(player, NOW))
        assertEquals(setOf(player), service.getBannedPlayers(NOW))
    }

    @Test
    fun `a lifted ban lets the player back in and stays on record`() {
        val ban = success(ban())
        assertTrue(writer.flushOnce())
        val lifted = success(service.unban(player, ban.id, staff, "Wrong player", NOW + 10))

        assertTrue(service.getActiveBans(player, NOW + 10).isEmpty())
        assertEquals(ban.copy(lift = BanLift(staff, NOW + 10, "Wrong player")), lifted)
        assertEquals(PlayerRecord(listOf(lifted)), reloaded())
        assertEquals(ModerationResult.Error.NOT_BANNED, service.unban(player, ban.id, staff, now = NOW + 20))
    }

    @Test
    fun `bans and warnings are the same after a restart`() {
        val ban = success(ban(BanScope.GAME_AND_DISCORD, expiresAt = NOW + 100))
        val warning = success(service.warn(player, "Alice", "Spamming", issuer = null, now = NOW))

        assertEquals(PlayerRecord(listOf(ban), listOf(warning)), reloaded())
    }

    private fun penalize(offense: String, penalty: Penalty, now: Long = NOW) =
        service.penalize(player, "Alice", offenses.getValue(offense), penalty, "Flew over a wall", staff, now = now)

    @Test
    fun `standard penalties last as long as they say, and their offense is the same after a restart`() {
        val warning = assertIs<Warning>(success(penalize("Harassment", Penalty.Warning)))
        val ban = assertIs<Ban>(success(penalize("Cheating", Penalty.TemporaryBan(30.days))))

        assertEquals("Harassment", warning.offense)
        assertEquals("Cheating", ban.offense)
        assertEquals(BanScope.GAME, ban.scope)
        assertEquals(NOW + 30.days.inWholeMilliseconds, ban.expiresAt)
        assertEquals(listOf(ban), enforced)
        assertEquals(PlayerRecord(listOf(ban), listOf(warning)), reloaded())
    }

    @Test
    fun `a permanent standard ban covers Discord if the offense does`() {
        val ban = assertIs<Ban>(success(penalize("ThreatsAndDoxxing", Penalty.PermanentBan)))

        assertNull(ban.expiresAt)
        assertEquals(BanScope.GAME_AND_DISCORD, ban.scope)
    }

    @Test
    fun `a harsher standard ban replaces the one a player is under`() {
        val first = assertIs<Ban>(success(penalize("ExploitingBugs", Penalty.TemporaryBan(7.days))))
        val second = assertIs<Ban>(success(penalize("BanEvasion", Penalty.PermanentBan, NOW + 10)))

        val replaced = first.copy(lift = BanLift(staff, NOW + 10, "Replaced by a harsher ban"))
        assertEquals(listOf(second), service.getActiveBans(player, NOW + 10))
        assertEquals(PlayerRecord(listOf(replaced, second)), reloaded())
    }

    @Test
    fun `a standard ban that is no longer than the current one is refused`() {
        val ban = assertIs<Ban>(success(penalize("Cheating", Penalty.TemporaryBan(30.days))))

        val shorter = penalize("ExploitingBugs", Penalty.TemporaryBan(7.days))
        val same = penalize("ExploitingBugs", Penalty.TemporaryBan(30.days))
        assertEquals(ModerationResult.Error.ALREADY_BANNED, shorter)
        assertEquals(ModerationResult.Error.ALREADY_BANNED, same)
        assertEquals(listOf(ban), service.getRecord(player).bans)
    }

    @Test
    fun `a longer ban from the game doesn't end a ban from Discord`() {
        val both = assertIs<Ban>(success(penalize("HateSpeech", Penalty.TemporaryBan(30.days))))
        val game = assertIs<Ban>(success(penalize("Cheating", Penalty.PermanentBan)))

        assertEquals(listOf(both, game), service.getActiveBans(player, NOW))
        assertEquals(game, service.getGameBan(player, NOW))
    }

    @Test
    fun `a ban from Discord doesn't stop a shorter standard ban from the game`() {
        val discord = success(ban(BanScope.DISCORD))
        val both = assertIs<Ban>(success(penalize("HateSpeech", Penalty.TemporaryBan(30.days))))

        assertEquals(listOf(discord, both), service.getActiveBans(player, NOW))
        assertEquals(both, service.getGameBan(player, NOW))
    }

    @Test
    fun `staff pick what a ban covers if the offense allows several`() {
        val offense = offenses.getValue("InappropriateContent")
        fun give(penalty: Penalty, scope: BanScope?) =
            service.penalize(player, "Alice", offense, penalty, "Lewd build", staff, scope = scope, now = NOW)

        success(give(Penalty.Warning, scope = null))
        assertEquals(ModerationResult.Error.NOT_STANDARD, give(Penalty.PermanentBan, scope = null))
        val ban = assertIs<Ban>(success(give(Penalty.PermanentBan, BanScope.DISCORD)))
        assertEquals(BanScope.DISCORD, ban.scope)
    }

    @Test
    fun `a ban can't cover what the offense doesn't`() {
        val result = service.penalize(
            player, "Alice", offenses.getValue("Cheating"), Penalty.PermanentBan, "Flying", staff,
            scope = BanScope.GAME_AND_DISCORD,
        )

        assertEquals(ModerationResult.Error.NOT_STANDARD, result)
        assertTrue(enforced.isEmpty())
    }

    @Test
    fun `a penalty the offense doesn't have isn't given`() {
        assertEquals(ModerationResult.Error.NOT_STANDARD, penalize("Cheating", Penalty.Warning))
        assertEquals(ModerationResult.Error.NOT_STANDARD, penalize("Cheating", Penalty.TemporaryBan(7.days)))
        assertEquals(PlayerRecord(), service.getRecord(player))
        assertTrue(enforced.isEmpty())
    }

    @Test
    fun `a ban needs a reason and an end in the future, and a warning needs a reason`() {
        assertEquals(ModerationResult.Error.NO_REASON, ban(reason = " "))
        assertEquals(ModerationResult.Error.INVALID_EXPIRY, ban(expiresAt = NOW))
        assertEquals(ModerationResult.Error.INVALID_EXPIRY, ban(expiresAt = Long.MAX_VALUE))
        assertEquals(ModerationResult.Error.NO_REASON, service.warn(player, "Alice", "", staff))
        assertEquals(PlayerRecord(), service.getRecord(player))
        assertTrue(enforced.isEmpty())
    }

    @Test
    fun `text Postgres can't store doesn't lose the ban`() {
        success(ban(reason = "Chea\u0000ting"))

        assertEquals("Cheating", reloaded().bans.single().reason)
    }

    @Test
    fun `offenses are saved by name, and stay after they're renamed or removed`() {
        val repository = ModerationRepository(TestDatabase.dataSource)
        repository.saveOffenses(offenses.values)
        assertEquals(offenses.mapValues { it.value.name }, savedOffenses())

        val renamed = offenses.values.first().copy(name = "Something else")
        repository.saveOffenses(listOf(renamed))
        assertEquals(offenses.mapValues { it.value.name } + (renamed.id to "Something else"), savedOffenses())
    }

    private fun savedOffenses(): Map<String, String> = buildMap {
        TestDatabase.dataSource.connection.use { connection ->
            connection.query("SELECT id, name FROM offense") { put(it.getString("id"), it.getString("name")) }
        }
    }

    @Test
    fun `loading throws if bans can't be read`() {
        TestDatabase.dataSource.connection.use { connection ->
            connection.createStatement().use { it.execute("ALTER TABLE player_ban RENAME TO player_ban_gone") }
            try {
                assertFailsWith<SQLException> { newService().load() }
            } finally {
                connection.createStatement().use { it.execute("ALTER TABLE player_ban_gone RENAME TO player_ban") }
            }
        }
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
