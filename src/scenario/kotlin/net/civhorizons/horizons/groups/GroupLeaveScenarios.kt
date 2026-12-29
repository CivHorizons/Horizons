package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.GroupScenarioValues.LAST_OWNER
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Leaving groups from the Groups menu.
 */
@Scenarios
class GroupLeaveScenarios : ScenarioSuite {

    @Scenario
    fun `a member leaves a group once they confirm`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Club", member)

        member.openGroup(group).expectShown("#LeaveNote", shown = false)
        member.click("#LeaveButton")
        member.expectPage("GroupLeavePage")
            .expectText("#Message", "Leave \"${group.path}\"? You'll need a new invite to come back.")
        member.click("#CancelButton")
        member.expectPage("GroupDetailPage")
        expectMember(group, member)

        member.click("#LeaveButton")
        member.expectPage("GroupLeavePage")
        member.click("#ConfirmButton")
        val home = member.expectPage("GroupsHomePage")
        home.expectText("#Status", "You left \"${group.path}\".")
        home.expectNothingBoundTo(group.uuid.toString())
        expectNotMember(group, member)
    }

    @Scenario
    fun `the only Owner can't leave until they make someone else an Owner`() = scenario {
        val owner = puppet("Owner")
        val heir = puppet("Heir", near = owner)
        val group = owner.createGroup("Keep", heir)

        val page = owner.openGroup(group)
        owner.click("#LeaveButton")
        page.expectText("#Status", LAST_OWNER)
        expectMember(group, owner, Group.DEFAULT_OWNER_ROLE)

        owner.assignRole(group, heir, Group.DEFAULT_OWNER_ROLE)
        // The scenario's own cleanup is by Owner, who is about to be out of the group
        onCleanUp { heir.puppet.playerRef?.let { groups.deleteGroup(it, group.uuid) } }
        owner.click("#LeaveButton")
        owner.expectPage("GroupLeavePage")
        owner.click("#ConfirmButton")
        owner.expectPage("GroupsHomePage")
        expectNotMember(group, owner)
    }

    @Scenario
    fun `a subgroup held through a parent names the group to leave, which leaves both`() = scenario {
        val owner = puppet("Owner")
        val citizen = puppet("Citizen", near = owner)
        val keep = owner.createGroup("Keep", citizen)
        val vault = owner.createSubgroup(keep, "Vault")
        owner.assignRole(vault, citizen, Group.DEFAULT_ADMIN_ROLE)

        val page = citizen.openGroup(vault)
        page.expectShown("#LeaveNote")
        page.expectText(
            "#LeaveNoteText",
            """You're in this group through "${keep.path}". To leave it, leave "${keep.path}".""",
        )
        page.expectShown("#LeaveButton", shown = false)

        citizen.openGroup(keep)
        citizen.click("#LeaveButton")
        citizen.expectPage("GroupLeavePage").expectText(
            "#Message",
            "Leave \"${keep.path}\"? You'll also leave these subgroups: ${vault.path}. " +
                "You'll need a new invite to come back.",
        )
        citizen.click("#ConfirmButton")
        citizen.expectPage("GroupsHomePage")
        expectNotMember(keep, citizen)
        expectNotMember(vault, citizen)
    }
}
