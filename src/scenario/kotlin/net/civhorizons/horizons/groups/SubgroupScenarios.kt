package net.civhorizons.horizons.groups

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.ScenarioItems.CHEST
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.GroupActionResult
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.OWNER_SPOT
import net.civhorizons.horizons.reinforcement.ReinforcementScenarioValues.USE_LOCKED
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Pos
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios
import net.civhorizons.puppet.scenario.pos

/**
 * Memberships on subgroups: who they let in, and who may manage them.
 *
 * Access scenarios build the tree Keep, Keep/Roads, Keep/Vault and Keep/Vault/Doors, with a chest reinforced to
 * each in a row in front of the owner.
 */
@Scenarios
class SubgroupScenarios : ScenarioSuite {

    private class Tree(val keep: Group, val roads: Group, val vault: Group, val doors: Group)

    private fun HorizonsScenarioContext.tree(owner: Actor): Tree {
        val keep = owner.createGroup("Keep")
        val roads = owner.createSubgroup(keep, "Roads")
        val vault = owner.createSubgroup(keep, "Vault")
        val doors = owner.createSubgroup(vault, "Doors")
        owner.placeReinforced(CHEST, KEEP_CHEST, keep)
        owner.placeReinforced(CHEST, ROADS_CHEST, roads)
        owner.placeReinforced(CHEST, VAULT_CHEST, vault)
        owner.placeReinforced(CHEST, DOORS_CHEST, doors)
        return Tree(keep, roads, vault, doors)
    }

    /**
     * Join [actor] to [group], invited by [owner].
     */
    private fun HorizonsScenarioContext.join(owner: Actor, group: Group, actor: Actor) {
        owner.invite(group, actor)
        action("${actor.name} accepts the invite to ${group.path}") {
            check(groups.acceptInvite(actor.playerRef, group.uuid) == GroupActionResult.Success) { "It failed" }
        }
    }

    /**
     * Expect [actor] to open exactly the chests in [opens] and be refused by the rest.
     */
    private fun HorizonsScenarioContext.expectOpensOnly(actor: Actor, vararg opens: Pos) {
        for (chest in CHESTS) {
            val opened = actor.use(chest)
            if (chest in opens) {
                expect("${actor.name} opened the chest at $chest") { if (!opened) fail("It was refused") }
            } else {
                // Quick repeats aren't sent again, so this looks at everything since they joined
                eventually("${actor.name} is told it's locked", explain = { "Sent: ${actor.notifications}" }) {
                    actor.notifications.any { it.key == USE_LOCKED }
                }
                expect("${actor.name} couldn't open the chest at $chest") { if (opened) fail("It did") }
            }
        }
    }

    @Scenario
    fun `a member of one subgroup opens only its chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val tree = tree(owner)

        join(owner, tree.doors, member)
        expectOpensOnly(member, DOORS_CHEST)
    }

    @Scenario
    fun `a member of a branch opens every chest in it`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val tree = tree(owner)

        join(owner, tree.vault, member)
        expectOpensOnly(member, VAULT_CHEST, DOORS_CHEST)
    }

    @Scenario
    fun `a member of the whole tree opens every chest`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val tree = tree(owner)

        join(owner, tree.keep, member)
        expectOpensOnly(member, *CHESTS.toTypedArray())
    }

    @Scenario
    fun `a member of two sibling branches opens both and nothing above them`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val tree = tree(owner)

        join(owner, tree.roads, member)
        join(owner, tree.vault, member)
        expectOpensOnly(member, ROADS_CHEST, VAULT_CHEST, DOORS_CHEST)
    }

    @Scenario
    fun `deleting a subgroup takes the subgroups below it too`() = scenario {
        val owner = puppet("Owner", OWNER_SPOT)
        val member = puppet("Member", near = owner)
        val tree = tree(owner)
        join(owner, tree.keep, member)

        owner.deleteGroup(tree.vault)
        eventually("Vault and Doors are deleted", explain = { "They aren't" }) {
            current(tree.vault).deleted && current(tree.doors).deleted
        }
        expectOpensOnly(member, KEEP_CHEST, ROADS_CHEST)
    }

    @Scenario
    fun `a subgroup admin manages only their part of the tree`() = scenario {
        val owner = puppet("Owner")
        val keeper = puppet("Keeper", near = owner)
        val citizen = puppet("Citizen", near = owner)
        val recruit = puppet("Recruit", near = owner)
        val keep = owner.createGroup("Keep", citizen)
        val roads = owner.createSubgroup(keep, "Roads")
        val vault = owner.createSubgroup(keep, "Vault", keeper)
        val doors = owner.createSubgroup(vault, "Doors")
        owner.assignRole(vault, keeper, Group.DEFAULT_ADMIN_ROLE)

        keeper.invite(doors, recruit)
        expect("${keeper.name} can't invite to Roads or Keep, or remove ${citizen.name}'s Keep membership") {
            val results = listOf(
                groups.invitePlayer(keeper.playerRef, roads.uuid, recruit.playerRef),
                groups.invitePlayer(keeper.playerRef, keep.uuid, recruit.playerRef),
                groups.removeMember(keeper.playerRef, vault.uuid, citizen.uuid),
            )
            val expected = listOf(
                // Keeper isn't on Roads or Keep at all, and those don't reveal themselves to non-members
                GroupActionResult.Error.NOT_FOUND,
                GroupActionResult.Error.NOT_FOUND,
                GroupActionResult.Error.NOT_MEMBER,
            )
            if (results != expected) fail("They returned $results")
        }
        expectMember(keep, citizen, Group.DEFAULT_MEMBER_ROLE)
    }

    @Scenario
    fun `a role on a subgroup doesn't outlast a promotion and demotion on its parent`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val keep = owner.createGroup("Keep", citizen)
        val vault = owner.createSubgroup(keep, "Vault")
        owner.assignRole(vault, citizen, Group.DEFAULT_ADMIN_ROLE)

        owner.assignRole(keep, citizen, Group.DEFAULT_ADMIN_ROLE)
        expectMember(vault, citizen, Group.DEFAULT_ADMIN_ROLE)
        owner.assignRole(keep, citizen, Group.DEFAULT_MEMBER_ROLE)
        expectMember(vault, citizen, Group.DEFAULT_MEMBER_ROLE)
    }

    private companion object {

        val KEEP_CHEST = pos(-3, 1, 0)
        val ROADS_CHEST = pos(-1, 1, 0)
        val VAULT_CHEST = pos(1, 1, 0)
        val DOORS_CHEST = pos(3, 1, 0)
        val CHESTS = listOf(KEEP_CHEST, ROADS_CHEST, VAULT_CHEST, DOORS_CHEST)
    }
}
