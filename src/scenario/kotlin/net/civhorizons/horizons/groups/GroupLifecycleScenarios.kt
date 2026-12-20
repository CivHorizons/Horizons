package net.civhorizons.horizons.groups

import net.civhorizons.horizons.groups.GroupScenarioValues.PAGE_SETTLE
import net.civhorizons.horizons.scenario
import net.civhorizons.puppet.scenario.Scenario
import net.civhorizons.puppet.scenario.ScenarioSuite

/**
 * Creating and deleting groups.
 */
class GroupLifecycleScenarios : ScenarioSuite {

    override val scenarios: List<Scenario> = listOf(

        scenario("a player creates a group from the Groups menu") {
            val owner = puppet("Owner")
            val name = uniqueName("Made")
            val groupsCalledName = { groups.getGroups(owner.uuid).values.filter { it.name == name } }

            // The menu makes this group, not the group step, so nothing else deletes it
            onCleanUp {
                val ownerRef = owner.playerRef ?: return@onCleanUp
                groupsCalledName().forEach { groups.deleteGroup(ownerRef, it.uuid) }
            }

            command(owner, "groups")
            expectPage(owner, "GroupsHomePage")

            click(owner, "#SidebarCreateButton")
            expectPage(owner, "GroupCreatePage")

            click(owner, "#CreateButton", name)
            expectPage(owner, "GroupDetailPage")

            expect("${owner.name} has exactly one group called $name") {
                if (groupsCalledName().size != 1) {
                    fail("${owner.name}'s groups are ${groups.getGroups(owner.uuid).values.map { it.name }}")
                }
            }
        },

        scenario("deleting a group removes it from every member's list") {
            val owner = puppet("Owner")
            val member = puppet("Member", 2, 1, 0)
            val group = createGroup("Club", owner, member)

            openGroup(owner, group)
            click(owner, "#DeleteButton")
            expectPage(owner, "ConfirmPage")
            click(owner, "#ConfirmButton")
            expectPage(owner, "GroupsHomePage")

            eventually("${group.name} is deleted", explain = { "It isn't" }) { current(group).deleted }
            command(member, "groups")
            val home = expectPage(member, "GroupsHomePage")
            expect("${member.name}'s list doesn't show ${group.name}") {
                val bound = home.boundTo(group.uuid.toString())
                if (bound.isNotEmpty()) fail("It still shows it: $bound")
            }
        },

        scenario("a blank or overlong group name is refused") {
            val owner = puppet("Owner")

            command(owner, "groups")
            expectPage(owner, "GroupsHomePage")
            click(owner, "#SidebarCreateButton")
            expectPage(owner, "GroupCreatePage")

            click(owner, "#CreateButton", "   ")
            click(owner, "#CreateButton", "N".repeat(Group.MAX_NAME_LENGTH + 1))
            pause(PAGE_SETTLE)
            expect("${owner.name} has no groups") {
                val made = groups.getGroups(owner.uuid).values.map { it.name }
                if (made.isNotEmpty()) fail("It made $made")
            }
            expect("${owner.name} is still on the create page") {
                val page = owner.page?.key
                if (page?.endsWith("GroupCreatePage") != true) fail("It is on $page")
            }
        },
    )
}
