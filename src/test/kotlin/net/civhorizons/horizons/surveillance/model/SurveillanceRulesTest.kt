package net.civhorizons.horizons.surveillance.model

import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupRole.Permission
import net.civhorizons.horizons.surveillance.SurveillanceConfig
import net.civhorizons.horizons.surveillance.model.SurveillanceRules.State
import net.civhorizons.horizons.util.BlockPos
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SurveillanceRulesTest {

    private val owner = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val stranger = UUID.randomUUID()
    private val group = Group.createDefault("Watchers", owner, "Owner").apply { acceptMember(member) }
    private val config = SurveillanceConfig()
    private val day = 24L * 60 * 60 * 1000

    private fun Group.acceptMember(player: UUID) {
        invites[player] = Group.GroupInviteData(inviter = owner, username = "Member")
        acceptInvite(player, "Member")
    }

    private fun block(lastVisit: Long = 0L) = SurveillanceBlock(
        id = UUID.randomUUID(),
        kind = SurveillanceKind.SENTINEL,
        group = group.uuid,
        name = "Gate",
        lastMemberVisit = lastVisit,
        createdAt = 0L,
    )

    @Test
    fun `range is a cube around the block, negatives included`() {
        val center = BlockPos(-1, 64, -33)
        assertTrue(SurveillanceRules.contains(center, 5, -6, 59, -38))
        assertTrue(SurveillanceRules.contains(center, 5, 4, 69, -28))
        assertFalse(SurveillanceRules.contains(center, 5, -7, 64, -33))
        assertFalse(SurveillanceRules.contains(center, 5, -1, 70, -33))
        assertFalse(SurveillanceRules.contains(center, 5, -1, 64, -27))
    }

    @Test
    fun `state follows days since a member visit`() {
        val visited = block(lastVisit = 0L)
        val dormantAt = config.dormantAfterDays * day
        val deactivatedAt = dormantAt + config.deactivateAfterDays * day

        assertEquals(State.ACTIVE, SurveillanceRules.state(visited, group, dormantAt - 1, config))
        assertEquals(State.DORMANT, SurveillanceRules.state(visited, group, dormantAt, config))
        assertEquals(State.DORMANT, SurveillanceRules.state(visited, group, deactivatedAt - 1, config))
        assertEquals(State.DEACTIVATED, SurveillanceRules.state(visited, group, deactivatedAt, config))
    }

    @Test
    fun `a deleted or missing group leaves the block orphaned`() {
        assertEquals(State.ORPHANED, SurveillanceRules.state(block(), null, 0L, config))
        val deleted = Group.createDefault("Gone", owner, "Owner").apply { deleted = true }
        assertEquals(State.ORPHANED, SurveillanceRules.state(block(), deleted, 0L, config))
        assertFalse(SurveillanceRules.canOpen(deleted, owner))
    }

    @Test
    fun `only active blocks alert, and only Sentinels log, dormant ones included`() {
        assertTrue(SurveillanceRules.alerts(State.ACTIVE))
        assertFalse(SurveillanceRules.alerts(State.DORMANT))
        assertTrue(SurveillanceRules.logs(SurveillanceKind.SENTINEL, State.DORMANT))
        assertFalse(SurveillanceRules.logs(SurveillanceKind.SENTINEL, State.DEACTIVATED))
        assertFalse(SurveillanceRules.logs(SurveillanceKind.SENTINEL, State.ORPHANED))
        assertFalse(SurveillanceRules.logs(SurveillanceKind.SENTRY, State.ACTIVE))
    }

    @Test
    fun `members are never watched`() {
        assertFalse(SurveillanceRules.watches(group, member))
        assertFalse(SurveillanceRules.watches(group, owner))
        assertTrue(SurveillanceRules.watches(group, stranger))
    }

    @Test
    fun `alerts need the permission and no mute`() {
        assertTrue(SurveillanceRules.hearsAlerts(group, member, emptySet()))
        assertFalse(SurveillanceRules.hearsAlerts(group, stranger, emptySet()))
        assertFalse(SurveillanceRules.hearsAlerts(group, member, setOf(Mute(member, group.uuid))))
        // Someone else's mute changes nothing
        assertTrue(SurveillanceRules.hearsAlerts(group, member, setOf(Mute(owner, group.uuid))))

        group.memberRole()!!.permissions = mapOf(Permission.RECEIVE_ALERTS to false)
        assertFalse(SurveillanceRules.hearsAlerts(group, member, emptySet()))
    }

    @Test
    fun `the page opens for readers and managers only`() {
        assertTrue(SurveillanceRules.canOpen(group, owner))
        assertTrue(SurveillanceRules.canOpen(group, member))
        assertFalse(SurveillanceRules.canManage(group, member))
        assertFalse(SurveillanceRules.canOpen(group, stranger))
    }

    @Test
    fun `cooldown and visit saving wait their time`() {
        assertTrue(SurveillanceRules.cooldownAllows(null, 0L, 60))
        assertFalse(SurveillanceRules.cooldownAllows(1_000L, 60_999L, 60))
        assertTrue(SurveillanceRules.cooldownAllows(1_000L, 61_000L, 60))

        val block = block(lastVisit = 0L)
        assertFalse(SurveillanceRules.shouldSaveVisit(block, 10 * 60_000L - 1, 10))
        assertTrue(SurveillanceRules.shouldSaveVisit(block, 10 * 60_000L, 10))
    }
}
