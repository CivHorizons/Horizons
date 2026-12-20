package net.civhorizons.horizons.reinforcement

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.ScenarioItems.STONE
import net.civhorizons.horizons.groups.Group
import net.civhorizons.horizons.groups.Group.GroupRole.Permission
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.BREAK_REINFORCED
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.USE_LOCKED
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.player.Puppet
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * Who may open a reinforced container.
 *
 * The block under test is at 0, 1, 0. Its group's members stand behind it, at z = -3, and strangers beside them.
 */
class ReinforcementAccessScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("a stranger can't open a reinforced chest, a member can") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 0, 1, -3)
            val stranger = puppet("Stranger", 2, 1, -3)
            val group = createGroup("Keep", owner, member)
            placeReinforced(owner, CHEST, 0, 1, 0, group)

            expectLocked(stranger)
            expectOpens(member)
        },

        scenario("a member whose role lacks Access can't open it") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 0, 1, -3)
            val group = createGroup("Keep", owner, member)
            placeReinforced(owner, CHEST, 0, 1, 0, group)

            setPermission(owner, group, Group.DEFAULT_MEMBER_ROLE, Permission.ACCESS, granted = false)
            expectLocked(member)
            expectOpens(owner)
        },

        scenario("a removed member loses access") {
            val owner = puppet("Owner", -2, 1, -3)
            val member = puppet("Member", 0, 1, -3)
            val group = createGroup("Keep", owner, member)
            placeReinforced(owner, CHEST, 0, 1, 0, group)
            expectOpens(member)

            removeMember(owner, group, member)
            expectLocked(member)
        },

        scenario("a deleted group's blocks grant nobody anything") {
            val owner = puppet("Owner", -2, 1, -3)
            val group = createGroup("Keep", owner)
            placeReinforced(owner, CHEST, 0, 1, 0, group)
            placeReinforced(owner, STONE, 2, 1, 0, group)

            deleteGroup(owner, group)
            expectLocked(owner)

            breakBlock(owner, 2, 1, 0)
            expectChat(owner, BREAK_REINFORCED)
            expectBlock(2, 1, 0, STONE)
        },
    )

    private fun HorizonsScenarioContext.expectLocked(puppet: Puppet) {
        val opened = tryUse(puppet, 0, 1, 0)
        expectChat(puppet, USE_LOCKED)
        expect("${puppet.name} couldn't open it") { if (opened) fail("It did") }
    }

    private fun HorizonsScenarioContext.expectOpens(puppet: Puppet) {
        val opened = tryUse(puppet, 0, 1, 0)
        expectNoChat(puppet, USE_LOCKED)
        expect("${puppet.name} opened it") { if (!opened) fail("It was refused") }
    }
}
