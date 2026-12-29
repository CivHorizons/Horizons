package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.GroupScenarioValues.PAGE_SETTLE
import net.civhorizons.horizons.groups.GroupScenarioValues.tooManyGroups
import net.civhorizons.horizons.groups.model.Group
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite
import net.civhorizons.puppet.scenario.Scenarios

/**
 * Creating and deleting groups.
 */
@Scenarios
class GroupLifecycleScenarios : ScenarioSuite {

    @Scenario
    fun `a player creates a group from the Groups menu`() = scenario {
        val owner = puppet("Owner")
        val name = uniqueGroupName("Made")
        val groupsCalledName = { groups.getGroups(owner.uuid).values.filter { it.name == name } }

        // The menu makes this group, not the group step, so nothing else deletes it
        onCleanUp {
            val ownerRef = owner.puppet.playerRef ?: return@onCleanUp
            groupsCalledName().forEach { groups.deleteGroup(ownerRef, it.uuid) }
        }

        owner.command("groups")
        owner.expectPage("GroupsHomePage")

        owner.click("#SidebarCreateButton")
        owner.expectPage("GroupCreatePage")

        owner.click("#CreateButton", name)
        owner.expectPage("GroupDetailPage")

        expect("${owner.name} has exactly one group called $name") {
            if (groupsCalledName().size != 1) {
                fail("${owner.name}'s groups are ${groups.getGroups(owner.uuid).values.map { it.name }}")
            }
        }
    }

    @Scenario
    fun `deleting a group removes it from every member's list`() = scenario {
        val owner = puppet("Owner")
        val member = puppet("Member", near = owner)
        val group = owner.createGroup("Club", member)

        owner.openGroup(group)
        owner.click("#DeleteButton")
        owner.expectPage("ConfirmPage")
        owner.click("#ConfirmButton")
        owner.expectPage("GroupsHomePage")

        eventually("${group.name} is deleted", explain = { "It isn't" }) { current(group).deleted }
        member.command("groups")
        member.expectPage("GroupsHomePage").expectNothingBoundTo(group.uuid.toString())
    }

    @Scenario
    fun `a blank, overlong or non-alphanumeric group name is refused`() = scenario {
        val owner = puppet("Owner")

        owner.command("groups")
        owner.expectPage("GroupsHomePage")
        owner.click("#SidebarCreateButton")
        owner.expectPage("GroupCreatePage")

        owner.click("#CreateButton", "   ")
        owner.click("#CreateButton", "N".repeat(Group.MAX_NAME_LENGTH + 1))
        owner.click("#CreateButton", uniqueGroupName("Icenia") + "/Vault")
        owner.click("#CreateButton", uniqueGroupName("New") + " Icenia")
        pause(PAGE_SETTLE)
        expect("${owner.name} has no groups") {
            val made = groups.getGroups(owner.uuid).values.map { it.name }
            if (made.isNotEmpty()) fail("It made $made")
        }
        expect("${owner.name} is still on the create page") {
            val page = owner.page.key
            if (page?.endsWith("GroupCreatePage") != true) fail("It is on $page")
        }
    }

    @Scenario
    fun `a group name another group has is refused, ignoring case`() = scenario {
        val owner = puppet("Owner")
        val rival = puppet("Rival", near = owner)
        val group = owner.createGroup("Keep")

        rival.command("groups")
        rival.expectPage("GroupsHomePage")
        rival.click("#SidebarCreateButton")
        rival.expectPage("GroupCreatePage")

        rival.click("#CreateButton", group.name.uppercase())
        pause(PAGE_SETTLE)
        expect("${rival.name} has no groups") {
            val made = groups.getGroups(rival.uuid).values.map { it.name }
            if (made.isNotEmpty()) fail("It made $made")
        }
        expect("${rival.name} is still on the create page") {
            val page = rival.page.key
            if (page?.endsWith("GroupCreatePage") != true) fail("It is on $page")
        }
    }

    @Scenario
    fun `a player at the group limit can't create another until they delete one`() = scenario {
        val owner = puppet("Owner")
        val limit = groups.maxTopLevelGroups
        val owned = (1..limit).map { owner.createGroup("Owned$it") }
        val name = uniqueGroupName("Extra")
        val groupsCalledName = { groups.getGroups(owner.uuid).values.filter { it.name == name } }

        // The menu makes this group, not the group step, so nothing else deletes it
        onCleanUp {
            val ownerRef = owner.puppet.playerRef ?: return@onCleanUp
            groupsCalledName().forEach { groups.deleteGroup(ownerRef, it.uuid) }
        }

        owner.command("groups")
        owner.expectPage("GroupsHomePage")
        owner.click("#SidebarCreateButton")
        val page = owner.expectPage("GroupCreatePage")

        owner.click("#CreateButton", name)
        page.expectText("#Status", tooManyGroups(limit))
        page.expectShown("#Status")
        expect("${owner.name} has no group called $name") {
            if (groupsCalledName().isNotEmpty()) fail("It was made, past the limit of $limit")
        }
        expect("${owner.name} is still on the create page") {
            if (page.key?.endsWith("GroupCreatePage") != true) fail("It is on ${page.key}")
        }

        owner.deleteGroup(owned.first())
        owner.click("#CreateButton", name)
        owner.expectPage("GroupDetailPage")
        expect("${owner.name} has exactly one group called $name") {
            if (groupsCalledName().size != 1) {
                fail("${owner.name}'s groups are ${groups.getGroups(owner.uuid).values.map { it.name }}")
            }
        }
    }
}
