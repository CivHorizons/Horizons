package net.civhorizons.horizons.groups

import net.civhorizons.horizons.HorizonsScenarioContext
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.groups.model.Group.GroupRole.Permission
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Actor
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Who a player sees on the map and compass, by the markers the server sent them.
 */
@Scenarios
class MapVisibilityScenarios : ScenarioSuite {

    @Scenario
    fun `players see each other on the map only while they share a group`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val stranger = puppet("Stranger", near = owner)
        // The stranger sharing a group with someone else proves their map is updating
        val friend = puppet("Friend", near = owner)
        stranger.createGroup("Others", friend)
        val group = owner.createGroup("Watch", member)

        expectSees(owner, member)
        expectSees(member, owner)
        expectSees(stranger, friend)
        expectHidden(stranger, owner)
        expectHidden(owner, stranger)

        owner.removeMember(group, member)
        expectHidden(owner, member)
        expectHidden(member, owner)
    }

    @Scenario
    fun `an invite shows nobody until it is accepted`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val invited = puppet("Invited", near = owner)
        // The invited player sharing a group with someone else proves their map is updating
        val friend = puppet("Friend", near = owner)
        invited.createGroup("Others", friend)
        val group = owner.createGroup("Watch", member)

        owner.invite(group, invited)
        expectSees(owner, member)
        expectSees(invited, friend)
        expectHidden(owner, invited)
        expectHidden(invited, owner)

        action("${invited.name} accepts") { groups.acceptInvite(invited.playerRef, group.uuid) }
        expectSees(owner, invited)
        expectSees(invited, owner)
    }

    @Scenario
    fun `a role without the permission sees nobody but is still seen`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Watch", member)
        expectSees(member, owner)

        owner.setPermission(group, Group.DEFAULT_MEMBER_ROLE, Permission.SEE_MEMBERS_ON_MAP, granted = false)
        expectHidden(member, owner)
        expectSees(owner, member)
    }

    @Scenario
    fun `a group's members and its subgroup's guests see each other`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val guest = puppet("Guest", near = owner)
        val farmer = puppet("Farmer", near = owner)
        val keep = owner.createGroup("Keep", citizen)
        val vault = owner.createSubgroup(keep, "Vault", guest)
        owner.createSubgroup(keep, "Farm", farmer)

        expectSees(citizen, guest)
        expectSees(guest, citizen)
        expectSees(farmer, citizen)
        expectHidden(guest, farmer)
        expectHidden(farmer, guest)

        owner.deleteGroup(vault)
        expectHidden(citizen, guest)
        expectHidden(guest, citizen)
    }

    @Scenario
    fun `a member can hide from a group in its menu, and show again`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Watch", member)
        expectSees(owner, member)

        val page = member.openGroup(group)
        page.click(HIDE_CHECKBOX)
        page.expectTextContaining("#Status", "now hidden from")
        expectHidden(owner, member)
        expectSees(member, owner)

        page.click(HIDE_CHECKBOX)
        expectSees(owner, member)
    }

    @Scenario
    fun `hiding from a group also hides from its subgroups`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val keep = owner.createGroup("Keep", member)
        val vault = owner.createSubgroup(keep, "Vault")
        expectSees(owner, member)

        val page = member.openGroup(keep)
        page.click(HIDE_CHECKBOX)
        expectHidden(owner, member)
        // The subgroup's page says why, and its checkbox is fixed
        page.click(page.selectorFor(vault.uuid.toString(), "#SidebarGroupList["))
        member.expectPage("GroupDetailPage")
            .expectTextContaining("#MapOptOut[0] #Description", "which covers its subgroups")
    }

    private fun Actor.sees(other: Actor): Boolean =
        "Player-${other.uuid}" in playerRef.worldMapTracker.sentMarkers

    private fun HorizonsScenarioContext.expectSees(viewer: Actor, other: Actor) =
        eventually("${viewer.name} sees ${other.name} on the map", explain = { "They don't" }) { viewer.sees(other) }

    private fun HorizonsScenarioContext.expectHidden(viewer: Actor, other: Actor) =
        eventually("${viewer.name} doesn't see ${other.name} on the map", explain = { "They do" }) {
            !viewer.sees(other)
        }

    private companion object {
        const val HIDE_CHECKBOX = "#MapOptOut[0] #CheckBox"
    }
}
