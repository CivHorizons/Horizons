package net.civhorizons.horizons.moderation.model

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class StaffRankTest {

    private val moderator = UUID.randomUUID()
    private val admin = UUID.randomUUID()
    private val week = Penalty.TemporaryBan(7.days)
    private val offense =
        Offense("Spam", "Spam", setOf(BanScope.GAME), listOf(Penalty.Warning, week, Penalty.PermanentBan))

    private fun ban(issuer: UUID?, createdAt: Long, expiresAt: Long?, replacedBy: UUID? = null, replacedAt: Long = 0) =
        Ban(
            UUID.randomUUID(), PLAYER, null, BanScope.GAME, null, "Spam", null, issuer, createdAt, expiresAt,
            replacedBy?.let { BanLift(it, replacedAt, BanLift.REPLACED) },
        )

    private fun mayModeratorLift(ban: Ban, vararg earlier: Ban) =
        StaffRank.MODERATOR.mayLift(ban, PlayerRecord(earlier.toList() + ban), moderator, NOW)

    @Test
    fun `moderators give standard penalties short of permanent, and admins anything`() {
        assertTrue(StaffRank.MODERATOR.mayGive(offense, Penalty.Warning))
        assertTrue(StaffRank.MODERATOR.mayGive(offense, week))
        assertFalse(StaffRank.MODERATOR.mayGive(offense, Penalty.PermanentBan))
        assertFalse(StaffRank.MODERATOR.mayGive(null, Penalty.Warning))

        assertTrue(StaffRank.ADMIN.mayGive(offense, Penalty.PermanentBan))
        assertTrue(StaffRank.ADMIN.mayGive(null, week))
    }

    @Test
    fun `only admins penalize staff`() {
        assertTrue(StaffRank.MODERATOR.mayPenalize(null))
        for (rank in StaffRank.entries) {
            assertFalse(StaffRank.MODERATOR.mayPenalize(rank))
            assertTrue(StaffRank.ADMIN.mayPenalize(rank))
        }
    }

    @Test
    fun `moderators lift only their own bans, and admins any`() {
        val theirs = ban(admin, createdAt = 10, expiresAt = null)
        assertTrue(mayModeratorLift(ban(moderator, createdAt = 10, expiresAt = null)))
        assertFalse(mayModeratorLift(theirs))
        assertFalse(mayModeratorLift(ban(null, createdAt = 10, expiresAt = null)))
        assertTrue(StaffRank.ADMIN.mayLift(theirs, PlayerRecord(listOf(theirs)), moderator, NOW))
    }

    @Test
    fun `a moderator can't end someone else's ban by replacing it and lifting their own`() {
        val first = ban(admin, createdAt = 10, expiresAt = NOW + 1, replacedBy = moderator, replacedAt = 20)
        val second = ban(moderator, createdAt = 20, expiresAt = NOW + 2, replacedBy = moderator, replacedAt = 30)
        val third = ban(moderator, createdAt = 30, expiresAt = NOW + 3)

        assertFalse(mayModeratorLift(third, first, second))
        assertTrue(mayModeratorLift(third, second))
    }

    @Test
    fun `a moderator is told beforehand if they couldn't lift a ban that replaces others`() {
        val theirs = ban(admin, createdAt = 10, expiresAt = NOW + 1)
        val own = ban(moderator, createdAt = 10, expiresAt = NOW + 1)
        val record = PlayerRecord(listOf(theirs, own))
        fun mayLift(rank: StaffRank, vararg replaced: Ban) =
            rank.mayLiftAfterReplacing(replaced.toList(), record, moderator, NOW)

        assertTrue(mayLift(StaffRank.MODERATOR))
        assertTrue(mayLift(StaffRank.MODERATOR, own))
        assertFalse(mayLift(StaffRank.MODERATOR, own, theirs))
        assertTrue(mayLift(StaffRank.ADMIN, own, theirs))
    }

    @Test
    fun `a replaced ban that would be over by now doesn't matter`() {
        val old = ban(admin, createdAt = 10, expiresAt = NOW, replacedBy = moderator, replacedAt = 20)
        assertTrue(mayModeratorLift(ban(moderator, createdAt = 20, expiresAt = null), old))
    }

    private companion object {
        const val NOW = 1_000L
        val PLAYER: UUID = UUID.randomUUID()
    }
}
