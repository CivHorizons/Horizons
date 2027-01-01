package net.civhorizons.horizons.reinforcement.model

import net.civhorizons.horizons.groups.defaultGroup
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.reinforcement.component.BlockReinforcement
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReinforcementRulesTest {

    private val owner = UUID.randomUUID()
    private val admin = UUID.randomUUID()
    private val member = UUID.randomUUID()
    private val outsider = UUID.randomUUID()

    private fun group(): Group {
        val group = defaultGroup("Test", owner, "Alice")
        listOf(admin to "Bob", member to "Carol").forEach { (player, name) ->
            group.invite(owner, player, name)
            group.acceptInvite(player, name)
        }
        group.setRole(owner, admin, group.roles.first { it.name == "Admin" }.uuid)
        return group
    }

    private fun reinforcement(strength: Float) =
        BlockReinforcement(UUID.randomUUID(), "Horizons_Reinforcement_Basic", strength, strength, "Rock_Stone", 0L)

    // --- damage ---

    @Test
    fun `hits from several attackers add up until the reinforcement is broken through`() {
        val r = reinforcement(3f)

        assertFalse(ReinforcementRules.applyDamage(r, 1f))
        assertFalse(ReinforcementRules.applyDamage(r, 1.5f))
        assertEquals(0.5f, r.health)
        assertTrue(ReinforcementRules.applyDamage(r, 0.5f))
    }

    @Test
    fun `negative or zero damage never heals or breaks`() {
        val r = reinforcement(2f)

        assertFalse(ReinforcementRules.applyDamage(r, 0f))
        assertFalse(ReinforcementRules.applyDamage(r, -5f))
        assertEquals(2f, r.health)
    }

    @Test
    fun `replacing needs a different material or missing strength`() {
        val r = reinforcement(5f)

        assertFalse(ReinforcementRules.shouldReplace(r, r.material))
        assertTrue(ReinforcementRules.shouldReplace(r, "Horizons_Reinforcement_Fortified"))
        r.health = 4f
        assertTrue(ReinforcementRules.shouldReplace(r, r.material))
    }

    @Test
    fun `a reinforcement is refundable until it has lost too much strength`() {
        val r = reinforcement(100f)

        assertTrue(ReinforcementRules.isRefundable(r, maxDamage = 0.25f))
        r.health = 75f
        assertTrue(ReinforcementRules.isRefundable(r, maxDamage = 0.25f))
        r.health = 74.5f
        assertFalse(ReinforcementRules.isRefundable(r, maxDamage = 0.25f))
    }

    // --- cracks ---

    @Test
    fun `cracks deepen to the reinforcement's remaining fraction`() {
        val r = reinforcement(100f).apply { health = 40f }

        // An intact block drops to 40% health
        assertEquals(0.6f, ReinforcementRules.crackDamage(1f, r), 0.0001f)
        // Partly regenerated cracks are brought back down
        assertEquals(0.2f, ReinforcementRules.crackDamage(0.6f, r), 0.0001f)
    }

    @Test
    fun `cracks never heal the block`() {
        val r = reinforcement(100f).apply { health = 90f }

        assertEquals(0f, ReinforcementRules.crackDamage(0.5f, r))
    }

    @Test
    fun `cracks stop short of breaking the block`() {
        val r = reinforcement(100f).apply { health = 0.01f }

        assertEquals(1f - ReinforcementRules.MIN_VISIBLE_HEALTH, ReinforcementRules.crackDamage(1f, r), 0.0001f)
        r.health = -3f
        assertEquals(1f - ReinforcementRules.MIN_VISIBLE_HEALTH, ReinforcementRules.crackDamage(1f, r), 0.0001f)
    }

    // --- permissions ---

    @Test
    fun `default roles reinforce and access, only admins and owners bypass`() {
        val group = group()

        listOf(owner, admin, member).forEach {
            assertTrue(ReinforcementRules.canReinforce(group, it))
            assertTrue(ReinforcementRules.canAccess(group, it))
        }
        assertTrue(ReinforcementRules.canBypass(group, owner, bypassEnabled = true))
        assertTrue(ReinforcementRules.canBypass(group, admin, bypassEnabled = true))
        assertFalse(ReinforcementRules.canBypass(group, member, bypassEnabled = true))
    }

    @Test
    fun `outsiders get nothing`() {
        val group = group()

        assertFalse(ReinforcementRules.canReinforce(group, outsider))
        assertFalse(ReinforcementRules.canAccess(group, outsider))
        assertFalse(ReinforcementRules.canBypass(group, outsider, bypassEnabled = true))
    }

    @Test
    fun `bypass needs the player's toggle as well as the permission`() {
        assertFalse(ReinforcementRules.canBypass(group(), owner, bypassEnabled = false))
    }

    @Test
    fun `a role without the permissions is locked out`() {
        val group = group()
        group.roles.first { it.name == "Member" }.permissions = setOf()

        assertFalse(ReinforcementRules.canReinforce(group, member))
        assertFalse(ReinforcementRules.canAccess(group, member))
    }

    @Test
    fun `a deleted or missing group grants nothing, even to its owner`() {
        val group = group().apply { deleted = true }

        assertFalse(ReinforcementRules.canReinforce(group, owner))
        assertFalse(ReinforcementRules.canAccess(group, owner))
        assertFalse(ReinforcementRules.canBypass(group, owner, bypassEnabled = true))
        assertFalse(ReinforcementRules.canAccess(null, owner))
    }
}
